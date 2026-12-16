import { describe, expect, it } from 'vitest'
import type { MeasurementResponse, TrendPoint } from '../../api/types'
import {
  decimalsFor,
  emptyRuns,
  fillBuckets,
  HOUR,
  hourSlots,
  latestValid,
  niceTicks,
  periodRange,
  sensorQuality,
  variableQuality,
} from './quality'

const T0 = Date.UTC(2004, 2, 11, 0)

function row(hour: number, variableCode: string, quality: MeasurementResponse['quality'], value?: number): MeasurementResponse {
  return { sensorId: 's', variableCode, time: new Date(T0 + hour * HOUR).toISOString(), value, quality, source: 'STREAM' }
}

function point(hour: number, validRatio = 1): TrendPoint {
  return { time: new Date(T0 + hour * HOUR).toISOString(), avg: 2, min: 1, max: 3, validRatio }
}

describe('periodRange', () => {
  it('ends after the bucket holding the latest measurement', () => {
    const range = periodRange(T0 + 17 * HOUR + 20 * 60_000, '24h')
    expect(range.to).toBe(T0 + 18 * HOUR)
    expect(range.to - range.from).toBe(24 * HOUR)
  })

  it('aligns 30 days on whole days', () => {
    const range = periodRange(T0 + 17 * HOUR, '30d')
    expect(range.to).toBe(T0 + 24 * HOUR)
    expect(range.from % (24 * HOUR)).toBe(0)
  })
})

describe('quality', () => {
  const range = { from: T0, to: T0 + 6 * HOUR }
  const rows = [
    row(0, 'CO', 'VALID', 2.1),
    row(0, 'T', 'VALID', 15),
    row(1, 'CO', 'OUT_OF_RANGE', 99),
    row(1, 'T', 'VALID', 15.5),
    row(2, 'CO', 'MISSING'),
    row(2, 'T', 'MISSING'),
    row(5, 'CO', 'MISSING'),
    row(5, 'CO', 'VALID', 2.4),
    row(5, 'T', 'VALID', 16),
  ]
  const slots = hourSlots(rows)

  it('counts absent hours as missing and keeps the best row of an hour', () => {
    expect(variableQuality(slots.get('CO'), range)).toEqual({ valid: 2, outOfRange: 1, missing: 3, expected: 6 })
    expect(latestValid(slots.get('CO'))).toBe(2.4)
  })

  it('counts runs of hours without any measurement as gaps', () => {
    const q = sensorQuality(slots, ['CO', 'T'], range)
    expect(q.expected).toBe(12)
    expect(q.valid).toBe(5)
    expect(q.gaps).toBe(1)
    expect(q.gapHours).toBe(3)
  })
})

describe('buckets', () => {
  it('fills the hours the API left out and finds empty runs', () => {
    const buckets = fillBuckets([point(0), point(1, 0.75), point(4)], { from: T0, to: T0 + 6 * HOUR }, HOUR)
    expect(buckets).toHaveLength(6)
    expect(emptyRuns(buckets)).toEqual([
      { first: 2, end: 4 },
      { first: 5, end: 6 },
    ])
  })
})

describe('niceTicks', () => {
  it('uses round steps', () => {
    expect(niceTicks(1.38, 3.14)).toEqual([1, 1.5, 2, 2.5, 3, 3.5])
    expect(niceTicks(0, 3.9)).toEqual([0, 1, 2, 3, 4])
    expect(niceTicks(87, 142)).toEqual([80, 100, 120, 140, 160])
    expect(decimalsFor(2.5)).toBe(1)
    expect(decimalsFor(0.25)).toBe(2)
  })
})
