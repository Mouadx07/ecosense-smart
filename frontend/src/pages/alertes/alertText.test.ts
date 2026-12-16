import { describe, expect, it } from 'vitest'
import type { AlertResponse, AlertRuleResponse } from '../../api/types'
import { formatPercent } from '../../lib/format'
import {
  alertSubtitle,
  alertTitle,
  alertValue,
  confirmedEarlyWarnings,
  groupByDay,
  mergeAlerts,
  raisedSince,
  statusFilterOf,
} from './alertText'

function alert(overrides: Partial<AlertResponse>): AlertResponse {
  return { id: 'a', status: 'OPEN', variableCode: 'CO', raisedAt: '2026-12-16T10:00:00Z', ...overrides } as AlertResponse
}

const rule = (overrides: Partial<AlertRuleResponse>) => overrides as AlertRuleResponse

describe('alert sentences', () => {
  it('describes an early warning with its probability', () => {
    const a = alert({ type: 'EARLY_WARNING', source: 'PREDICTION', probability: 0.72, modelType: 'TRANSFORMER_MT' })
    expect(alertTitle(a)).toBe('CO au-dessus du seuil dans ~6 h')
    expect(alertSubtitle(a, 'AIRQ-01')).toBe('Anticipée · AIRQ-01 · multitâche')
    expect(alertValue(a, 'mg/m3')).toBe('p 0,72')
  })

  it('tells a forecast threshold from a measured one', () => {
    const predicted = alert({ type: 'THRESHOLD', source: 'PREDICTION', variableCode: 'T', predictedValue: 21.1 })
    expect(alertTitle(predicted)).toBe('T prévue au-dessus du seuil')
    expect(alertSubtitle(predicted, 'JENA-01')).toBe('Seuil sur prévision +6 h · JENA-01')
    expect(alertValue(predicted, 'degC')).toBe('21,1 °C')
    const measured = alert({ type: 'THRESHOLD', source: 'OBSERVATION', observedValue: 4.38 })
    expect(alertTitle(measured)).toBe('CO au-dessus du seuil')
    expect(alertValue(measured, undefined)).toBe('4,38')
  })

  it('gives the outlier gap in sigmas when the rule is known', () => {
    const a = alert({ type: 'OUTLIER', variableCode: 'NO2', observedValue: 168, residual: 51, thresholdValue: 45 })
    expect(alertTitle(a)).toBe('NO2 anormalement haut')
    expect(alertSubtitle(a, 'AIRQ-01', rule({ sigmaFactor: 3 }))).toBe('Anomalie · AIRQ-01 · écart 3,4 σ')
    expect(alertSubtitle(a, 'AIRQ-01')).toBe('Anomalie · AIRQ-01')
    expect(alertValue(a, 'ug/m3')).toBe('168 µg/m³')
    expect(alertTitle(alert({ type: 'OUTLIER', residual: -2 }))).toBe('CO anormalement bas')
  })

  it('writes model drift as a ratio', () => {
    const a = alert({ type: 'MODEL_DRIFT', modelType: 'GRU', driftRatio: 1.62 })
    expect(alertTitle(a)).toBe('Erreur du GRU 1,6 fois la normale')
    expect(alertSubtitle(a, 'AIRQ-01', rule({ driftWindowHours: 24 }))).toBe('Dérive de modèle · AIRQ-01 · 24 h')
    expect(alertValue(a, undefined)).toBe('×1,6')
  })
})

describe('alert lists', () => {
  it('reads the status filter from the URL, À traiter by default', () => {
    expect(statusFilterOf('resolues')).toBe('RESOLVED')
    expect(statusFilterOf(null)).toBe('OPEN')
    expect(statusFilterOf('nimporte')).toBe('OPEN')
  })

  it('keeps one entry per id, newest first', () => {
    const open = alert({ id: 'x', raisedAt: '2026-12-16T08:00:00Z', history: [{ status: 'OPEN', changedBy: 's', changedAt: '' }] })
    const acked = alert({
      id: 'x',
      status: 'ACKNOWLEDGED',
      raisedAt: '2026-12-16T08:00:00Z',
      history: [
        { status: 'OPEN', changedBy: 's', changedAt: '' },
        { status: 'ACKNOWLEDGED', changedBy: 'u', changedAt: '' },
      ],
    })
    const newer = alert({ id: 'y', raisedAt: '2026-12-16T09:00:00Z' })
    const merged = mergeAlerts([open], [acked, newer])
    expect(merged.map((a) => a.id)).toEqual(['y', 'x'])
    expect(merged[1].status).toBe('ACKNOWLEDGED')
    expect(raisedSince(merged, Date.parse('2026-12-16T08:30:00Z'))).toBe(1)
  })

  it('counts confirmed early warnings among resolved ones', () => {
    const resolved = (id: string, comment: string) =>
      alert({ id, type: 'EARLY_WARNING', status: 'RESOLVED', history: [{ status: 'RESOLVED', changedBy: 's', changedAt: '', comment }] })
    const stats = confirmedEarlyWarnings([
      resolved('1', 'dépassement confirmé'),
      resolved('2', 'non confirmé'),
      resolved('3', 'dépassement confirmé'),
      alert({ id: '4', type: 'THRESHOLD', status: 'RESOLVED' }),
    ])
    expect(stats).toEqual({ confirmed: 2, total: 3, text: formatPercent(2 / 3) })
    expect(confirmedEarlyWarnings([]).text).toBe('—')
  })

  it('groups by local day', () => {
    const now = new Date(2026, 11, 16, 18).getTime()
    const at = (day: number, hour: number) => alert({ id: `${day}-${hour}`, raisedAt: new Date(2026, 11, day, hour).toISOString() })
    const groups = groupByDay([at(16, 17), at(16, 9), at(15, 9), at(12, 9)], now)
    expect(groups.map((g) => [g.label, g.alerts.length])).toEqual([
      ["Aujourd'hui", 2],
      ['Hier', 1],
      ['12 décembre 2026', 1],
    ])
  })
})
