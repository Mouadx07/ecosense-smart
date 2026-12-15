import { describe, expect, it } from 'vitest'
import {
  formatDate,
  formatDateHour,
  formatDateTime,
  formatHorizon,
  formatInterval,
  formatLatency,
  formatMeasured,
  formatNumber,
  formatPercent,
  formatRelative,
  formatTime,
} from './format'

const NNBSP = ' '
const at = Date.UTC(2004, 2, 11, 17, 4, 9)

describe('formatNumber', () => {
  it('uses a decimal comma and fixed decimals', () => {
    expect(formatNumber(3.6249, 2)).toBe('3,62')
    expect(formatNumber(0.72, 2)).toBe('0,72')
    expect(formatNumber(4, 2)).toBe('4,00')
  })

  it('groups thousands with a narrow no-break space', () => {
    expect(formatNumber(1254, 0)).toBe(`1${NNBSP}254`)
    expect(formatNumber(41585, 0)).toBe(`41${NNBSP}585`)
  })

  it('writes a dash when there is no number', () => {
    expect(formatNumber(null)).toBe('—')
    expect(formatNumber(undefined)).toBe('—')
    expect(formatNumber(Number.NaN)).toBe('—')
  })
})

describe('formatMeasured', () => {
  it('writes manquant for a missing measurement', () => {
    expect(formatMeasured(null)).toBe('manquant')
    expect(formatMeasured(13.14, 1)).toBe('13,1')
  })
})

describe('other numbers', () => {
  it('formats percent, interval, horizon and latency', () => {
    expect(formatPercent(0.9)).toBe('90 %')
    expect(formatInterval(2.49, 6.71)).toBe('2,49 – 6,71')
    expect(formatInterval(null, 6.71)).toBe('—')
    expect(formatHorizon(6)).toBe('+6 h')
    expect(formatLatency(1234)).toBe(`1${NNBSP}234 ms`)
  })
})

describe('dates', () => {
  it('writes the French long date', () => {
    expect(formatDate(at, 'UTC')).toBe('11 mars 2004')
  })

  it('writes hourly points as "11 mars 2004, 17 h"', () => {
    expect(formatDateHour(at, 'UTC')).toBe('11 mars 2004, 17 h')
    expect(formatDateHour(Date.UTC(2004, 2, 11, 9), 'UTC')).toBe('11 mars 2004, 9 h')
  })

  it('writes times as 17:04', () => {
    expect(formatTime(at, 'UTC')).toBe('17:04')
    expect(formatTime(Date.UTC(2004, 2, 11, 0, 5), 'UTC')).toBe('00:05')
    expect(formatDateTime(at, 'UTC')).toBe('11 mars 2004, 17:04')
  })

  it('accepts ISO strings', () => {
    expect(formatDateHour('2004-03-11T17:00:00Z', 'UTC')).toBe('11 mars 2004, 17 h')
  })
})

describe('formatRelative', () => {
  const now = at
  it('counts seconds, minutes, hours and days', () => {
    expect(formatRelative(now - 2_000, now)).toBe('il y a 2 s')
    expect(formatRelative(now - 5 * 60_000, now)).toBe('il y a 5 min')
    expect(formatRelative(now - 3 * 3_600_000, now)).toBe('il y a 3 h')
    expect(formatRelative(now - 2 * 86_400_000, now)).toBe('il y a 2 j')
  })

  it('says à l’instant under one second or in the future', () => {
    expect(formatRelative(now, now)).toBe("à l'instant")
    expect(formatRelative(now + 5_000, now)).toBe("à l'instant")
  })
})
