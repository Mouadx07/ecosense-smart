import type { MeasurementResponse, TrendPoint } from '../../api/types'

export const HOUR = 3_600_000
export const DAY = 24 * HOUR

export type Period = '24h' | '7d' | '30d'

export interface PeriodSpec {
  hours: number
  bucket: '1h' | '1d'
  bucketMs: number
  /** « 7 derniers jours, par heure » */
  phrase: string
  /** « Mesures sur 7 jours » */
  span: string
}

export const PERIODS: Record<Period, PeriodSpec> = {
  '24h': { hours: 24, bucket: '1h', bucketMs: HOUR, phrase: '24 dernières heures, par heure', span: '24 h' },
  '7d': { hours: 168, bucket: '1h', bucketMs: HOUR, phrase: '7 derniers jours, par heure', span: '7 jours' },
  '30d': { hours: 720, bucket: '1d', bucketMs: DAY, phrase: '30 derniers jours, par jour', span: '30 jours' },
}

export interface Range {
  from: number
  to: number
}

/** The period ends with the bucket holding the latest measurement, so buckets line up with the API's. */
export function periodRange(latest: number, period: Period): Range {
  const { hours, bucketMs } = PERIODS[period]
  const to = Math.floor(latest / bucketMs) * bucketMs + bucketMs
  return { from: to - hours * HOUR, to }
}

export function bucketStarts(range: Range, bucketMs: number): number[] {
  const starts: number[] = []
  for (let t = range.from; t < range.to; t += bucketMs) starts.push(t)
  return starts
}

export type Quality = MeasurementResponse['quality']

export interface Slot {
  quality: Quality
  value: number | null
}

const RANK: Record<Quality, number> = { VALID: 2, OUT_OF_RANGE: 1, MISSING: 0 }

/** One slot per variable and hour; when an hour holds several rows the best quality wins. */
export function hourSlots(rows: MeasurementResponse[]): Map<string, Map<number, Slot>> {
  const byVariable = new Map<string, Map<number, Slot>>()
  for (const row of rows) {
    const hour = Math.floor(Date.parse(row.time) / HOUR) * HOUR
    let slots = byVariable.get(row.variableCode)
    if (!slots) {
      slots = new Map()
      byVariable.set(row.variableCode, slots)
    }
    const current = slots.get(hour)
    if (!current || RANK[row.quality] > RANK[current.quality]) {
      slots.set(hour, { quality: row.quality, value: typeof row.value === 'number' ? row.value : null })
    }
  }
  return byVariable
}

export interface VariableQuality {
  valid: number
  outOfRange: number
  missing: number
  expected: number
}

export function variableQuality(slots: Map<number, Slot> | undefined, range: Range): VariableQuality {
  const expected = Math.round((range.to - range.from) / HOUR)
  let valid = 0
  let outOfRange = 0
  for (const [hour, slot] of slots ?? []) {
    if (hour < range.from || hour >= range.to) continue
    if (slot.quality === 'VALID') valid++
    else if (slot.quality === 'OUT_OF_RANGE') outOfRange++
  }
  return { valid, outOfRange, missing: expected - valid - outOfRange, expected }
}

export interface SensorQuality extends VariableQuality {
  /** Runs of hours where no variable has a value at all. */
  gaps: number
  gapHours: number
}

export function sensorQuality(slots: Map<string, Map<number, Slot>>, variables: string[], range: Range): SensorQuality {
  const total: SensorQuality = { valid: 0, outOfRange: 0, missing: 0, expected: 0, gaps: 0, gapHours: 0 }
  for (const code of variables) {
    const q = variableQuality(slots.get(code), range)
    total.valid += q.valid
    total.outOfRange += q.outOfRange
    total.missing += q.missing
    total.expected += q.expected
  }
  let inGap = false
  for (let hour = range.from; hour < range.to; hour += HOUR) {
    const empty = variables.every((code) => {
      const quality = slots.get(code)?.get(hour)?.quality
      return quality === undefined || quality === 'MISSING'
    })
    if (empty) {
      total.gapHours++
      if (!inGap) total.gaps++
    }
    inGap = empty
  }
  return total
}

export function latestValid(slots: Map<number, Slot> | undefined): number | null {
  let best: { hour: number; value: number } | null = null
  for (const [hour, slot] of slots ?? []) {
    if (slot.quality === 'VALID' && slot.value !== null && (!best || hour > best.hour)) best = { hour, value: slot.value }
  }
  return best?.value ?? null
}

export interface Bucket {
  start: number
  point: TrendPoint | null
}

/** Every bucket of the period; the API leaves out buckets without a valid value. */
export function fillBuckets(points: TrendPoint[] | undefined, range: Range, bucketMs: number): Bucket[] {
  const byTime = new Map<number, TrendPoint>()
  for (const p of points ?? []) byTime.set(Date.parse(p.time), p)
  return bucketStarts(range, bucketMs).map((start) => ({ start, point: byTime.get(start) ?? null }))
}

export interface Gap {
  first: number
  /** Index after the last empty bucket. */
  end: number
}

export function emptyRuns(buckets: Bucket[]): Gap[] {
  const runs: Gap[] = []
  let first = -1
  buckets.forEach((b, i) => {
    if (b.point === null && first < 0) first = i
    if (b.point !== null && first >= 0) {
      runs.push({ first, end: i })
      first = -1
    }
  })
  if (first >= 0) runs.push({ first, end: buckets.length })
  return runs
}

export function extent(buckets: Bucket[]): [number, number] | null {
  let lo = Infinity
  let hi = -Infinity
  for (const { point } of buckets) {
    if (!point) continue
    lo = Math.min(lo, point.min)
    hi = Math.max(hi, point.max)
  }
  return Number.isFinite(lo) ? [lo, hi] : null
}

/** Round ticks (1, 2, 2,5, 5 × 10ⁿ) covering the values with about four intervals. */
export function niceTicks(lo: number, hi: number, intervals = 4): number[] {
  if (lo === hi) {
    const pad = Math.abs(lo) * 0.1 || 1
    lo -= pad
    hi += pad
  }
  const raw = (hi - lo) / intervals
  const magnitude = 10 ** Math.floor(Math.log10(raw))
  const step = [1, 2, 2.5, 5, 10].map((m) => m * magnitude).find((s) => s >= raw) ?? 10 * magnitude
  const start = Math.floor(lo / step) * step
  const ticks: number[] = []
  for (let v = start; v < hi + step * 1e-9; v += step) ticks.push(Number(v.toPrecision(12)))
  if (ticks[ticks.length - 1] < hi) ticks.push(Number((start + ticks.length * step).toPrecision(12)))
  return ticks
}

/** Decimals needed to write a tick step exactly (2,5 → 1, 0,25 → 2). */
export function decimalsFor(step: number): number {
  let decimals = 0
  while (decimals < 4 && Math.abs(Math.round(step * 10 ** decimals) - step * 10 ** decimals) > 1e-6) decimals++
  return decimals
}

/** Display precision of a measured value: three significant figures, whole numbers for percentages. */
export function valueDecimals(value: number | null | undefined, unit?: string): number {
  if (unit === '%' || typeof value !== 'number') return 0
  const size = Math.abs(value)
  if (size >= 100) return 0
  if (size >= 10) return 1
  return 2
}
