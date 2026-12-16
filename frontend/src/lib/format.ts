const numberFormats = new Map<number, Intl.NumberFormat>()

function numberFormat(decimals: number): Intl.NumberFormat {
  let format = numberFormats.get(decimals)
  if (!format) {
    format = new Intl.NumberFormat('fr-FR', { minimumFractionDigits: decimals, maximumFractionDigits: decimals })
    numberFormats.set(decimals, format)
  }
  return format
}

function isNumber(value: number | null | undefined): value is number {
  return typeof value === 'number' && Number.isFinite(value)
}

/** fr-FR number with fixed decimals; `—` when the API gave no number. */
export function formatNumber(value: number | null | undefined, decimals = 2): string {
  return isNumber(value) ? numberFormat(decimals).format(value) : '—'
}

/** A measured value: a missing measurement is written `manquant`. */
export function formatMeasured(value: number | null | undefined, decimals = 2): string {
  return isNumber(value) ? numberFormat(decimals).format(value) : 'manquant'
}

export function formatPercent(ratio: number | null | undefined, decimals = 0): string {
  return isNumber(ratio) ? `${numberFormat(decimals).format(ratio * 100)} %` : '—'
}

export function formatInterval(lower: number | null | undefined, upper: number | null | undefined, decimals = 2): string {
  if (!isNumber(lower) || !isNumber(upper)) return '—'
  return `${formatNumber(lower, decimals)} – ${formatNumber(upper, decimals)}`
}

export function formatHorizon(hours: number): string {
  return `+${hours} h`
}

export function formatLatency(ms: number | null | undefined): string {
  return isNumber(ms) ? `${numberFormat(0).format(ms)} ms` : '—'
}

type DateInput = string | number | Date

function toDate(value: DateInput): Date {
  return value instanceof Date ? value : new Date(value)
}

function parts(value: DateInput, options: Intl.DateTimeFormatOptions, timeZone?: string) {
  const result: Record<string, string> = {}
  for (const part of new Intl.DateTimeFormat('fr-FR', { ...options, timeZone }).formatToParts(toDate(value))) {
    result[part.type] = part.value
  }
  return result
}

/** "11 mars 2004" */
export function formatDate(value: DateInput, timeZone?: string): string {
  const p = parts(value, { day: 'numeric', month: 'long', year: 'numeric' }, timeZone)
  return `${p.day} ${p.month} ${p.year}`
}

/** "17:04" */
export function formatTime(value: DateInput, timeZone?: string): string {
  const p = parts(value, { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }, timeZone)
  return `${p.hour}:${p.minute}`
}

/** "11 mars 2004, 17 h" — hourly data points. */
export function formatDateHour(value: DateInput, timeZone?: string): string {
  const p = parts(value, { hour: 'numeric', hourCycle: 'h23' }, timeZone)
  return `${formatDate(value, timeZone)}, ${Number(p.hour)} h`
}

/** "11 mars 2004, 17:04" */
export function formatDateTime(value: DateInput, timeZone?: string): string {
  return `${formatDate(value, timeZone)}, ${formatTime(value, timeZone)}`
}

/** "il y a 2 s", "il y a 5 min", "il y a 3 h", "il y a 2 j" */
export function formatRelative(value: DateInput, now: DateInput = Date.now()): string {
  const seconds = Math.floor((toDate(now).getTime() - toDate(value).getTime()) / 1000)
  if (seconds < 1) return "à l'instant"
  if (seconds < 60) return `il y a ${seconds} s`
  const minutes = Math.floor(seconds / 60)
  if (minutes < 60) return `il y a ${minutes} min`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `il y a ${hours} h`
  return `il y a ${Math.floor(hours / 24)} j`
}

const UNIT_LABELS: Record<string, string> = {
  'mg/m3': 'mg/m³',
  'ug/m3': 'µg/m³',
  'g/m3': 'g/m³',
  degC: '°C',
  raw: 'brut',
}

/** Units as stored (`mg/m3`, `degC`) written for reading. */
export function formatUnit(unit: string | null | undefined): string {
  if (!unit) return ''
  return UNIT_LABELS[unit] ?? unit
}
