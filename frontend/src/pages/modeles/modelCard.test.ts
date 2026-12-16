import { describe, expect, it } from 'vitest'
import type { AlertResponse, EvaluationResponse, ModelInfo, PredictionResponse } from '../../api/types'
import { testScores } from '../previsions/comparison'
import {
  bestBadge,
  coverageOf,
  latencySummary,
  latestDrift,
  median,
  relativeGap,
  trainedAt,
  variableErrors,
  verdict,
  verdictSentence,
} from './modelCard'

const h = (a: number, b: number, c: number) => ({ 1: a, 6: b, 24: c })

function model(modelType: string, windowSize: number, metrics: Record<string, unknown>, card: Record<string, unknown> = {}): ModelInfo {
  return {
    dataset: 'UCI_AIR_QUALITY',
    modelType,
    version: '3.1.1',
    variables: ['CO(GT)', 'T'],
    windowSize,
    horizons: [1, 6, 24],
    target: 'CO(GT)',
    card: { ...card, test_metrics: metrics },
  }
}

const gruToday = model('GRU', 24, {
  selected_seed: 42,
  test_mae_target_by_horizon: h(0.482, 0.777, 0.96),
  window_comparison: {
    '24': { test_mae_target_by_horizon: h(0.4809, 0.7794, 0.927), val_mae_target_tuning: 0.8653 },
    '48': { val_mae_target_tuning: 0.8682, test_mae_target_by_horizon: h(0.4844, 0.784, 0.9188), seeds: [42, 123, 456] },
  },
})

describe('verdictSentence', () => {
  it('names the horizons each model wins', () => {
    expect(verdictSentence(h(0.5, 0.8, 0.79), h(0.48, 0.77, 0.81))).toBe('Le Transformer fait mieux à +1 h et +6 h, le GRU à +24 h')
  })

  it('says when one model wins everywhere', () => {
    expect(verdictSentence(h(0.4, 0.7, 0.8), h(0.5, 0.8, 0.9))).toBe('Le GRU fait mieux à tous les horizons (+1 h, +6 h et +24 h)')
  })

  it('has nothing to say without numbers', () => {
    expect(verdictSentence({ 1: null, 6: null, 24: null }, h(1, 1, 1))).toBeNull()
  })
})

describe('verdict', () => {
  const transformer = model('TRANSFORMER', 48, { test_mae_target_by_horizon: h(0.53, 0.858, 0.791) })

  it('compares at the same window when the GRU card has test numbers at 48 h', () => {
    const result = verdict(gruToday, transformer, h(0.482, 0.777, 0.96), h(0.53, 0.858, 0.791))
    expect(result?.kind).toBe('same-window')
    if (result?.kind !== 'same-window') return
    expect(result.window).toBe(48)
    expect(result.rows[0].mae[6]).toBe(0.784)
    expect(result.tuned).toEqual({ window: 24, mae6: 0.7794 })
  })

  it('says the windows differ when the 48 h test numbers are missing', () => {
    const gru = model('GRU', 24, {
      test_mae_target_by_horizon: h(0.482, 0.777, 0.96),
      window_comparison: { '24': { val_mae_target_tuning: 0.865 }, '48': { val_mae_target_tuning: 0.868 } },
    })
    const result = verdict(gru, transformer, h(0.482, 0.777, 0.96), h(0.53, 0.858, 0.791))
    expect(result?.kind).toBe('different-windows')
    if (result?.kind !== 'different-windows') return
    expect(result.tuning).toEqual({ other: 0.868, own: 0.865 })
    expect(result.rows[0].windowSize).toBe(24)
  })

  it('still compares when the card has no window comparison at all', () => {
    const gru = model('GRU', 24, { test_mae_target_by_horizon: h(0.482, 0.777, 0.96) })
    const result = verdict(gru, transformer, h(0.482, 0.777, 0.96), h(0.53, 0.858, 0.791))
    expect(result?.kind).toBe('different-windows')
    if (result?.kind === 'different-windows') expect(result.tuning).toBeNull()
  })
})

describe('bestBadge', () => {
  it('follows the displayed scores, GRU and Transformer only', () => {
    const scores = testScores([
      model('GRU', 24, { test_mae_target_by_horizon: h(0.48, 0.78, 0.96) }),
      model('TRANSFORMER', 48, { test_mae_target_by_horizon: h(0.53, 0.86, 0.79) }),
      model('TRANSFORMER_MT', 48, { test_mae_target_by_horizon: h(0.4, 0.7, 0.7) }),
    ])
    expect(bestBadge(scores.best, 'GRU')).toBe('Meilleur +1 h · +6 h')
    expect(bestBadge(scores.best, 'TRANSFORMER')).toBe('Meilleur +24 h')
    expect(bestBadge(scores.best, 'TRANSFORMER_MT')).toBeNull()
  })
})

describe('latency', () => {
  it('takes the median of the most recent predictions', () => {
    const predictions = [3, 1, 2, 100].map(
      (latencyMs, i) => ({ latencyMs, createdAt: new Date(Date.UTC(2026, 0, 1, i)).toISOString() }) as PredictionResponse,
    )
    expect(latencySummary(predictions, 3)).toEqual({ median: 2, count: 3 })
    expect(median([1, 2, 3, 4])).toBe(2.5)
    expect(latencySummary([])).toEqual({ median: null, count: 0 })
  })
})

describe('variableErrors', () => {
  it('reads every variable from the exported card', () => {
    const card = model('GRU', 24, { test_mae_by_variable: { 'CO(GT)': h(0.48, 0.78, 0.96), T: { '6': 1.2 } } })
    expect(variableErrors(card, 'test_mae_by_variable')).toEqual({ 'CO(GT)': h(0.48, 0.78, 0.96), T: { 1: null, 6: 1.2, 24: null } })
  })

  it('is null before the notebook export', () => {
    expect(variableErrors(model('GRU', 24, {}), 'test_mae_by_variable')).toBeNull()
  })
})

describe('production', () => {
  const row = (modelType: string, count: number, intervalCoverage: number | null, variableCode = 'CO'): EvaluationResponse => ({
    modelType,
    horizonHours: 6,
    variableCode,
    count,
    mae: 0.8,
    rmse: 1,
    intervalCoverage,
  })

  it('weights the coverage of the main variable by scored forecasts', () => {
    const result = coverageOf([row('GRU', 30, 0.9), row('TRANSFORMER', 10, 0.8), row('GRU', 50, 0.1, 'T'), row('GRU', 5, null)], 'CO')
    expect(result.count).toBe(40)
    expect(result.ratio).toBeCloseTo(0.875)
  })

  it('hides a coverage computed on too few forecasts', () => {
    expect(coverageOf([row('GRU', 4, 0.9)], 'CO').ratio).toBeNull()
  })

  it('picks the latest drift alert of the dataset stations', () => {
    const alert = (id: string, sensorId: string, raisedAt: string) =>
      ({ id, sensorId, type: 'MODEL_DRIFT', driftRatio: 1.6, raisedAt }) as AlertResponse
    const alerts = [alert('a', 's1', '2026-01-01T00:00:00Z'), alert('b', 's1', '2026-01-02T00:00:00Z'), alert('c', 's2', '2026-01-03T00:00:00Z')]
    expect(latestDrift(alerts, new Set(['s1']))?.id).toBe('b')
  })

  it('computes the gap to the test error', () => {
    expect(relativeGap(0.81, 0.76)).toBeCloseTo(0.0658, 3)
    expect(relativeGap(null, 0.76)).toBeNull()
  })
})

describe('trainedAt', () => {
  it('accepts ISO text and epoch seconds', () => {
    expect(trainedAt(model('GRU', 24, {}, { trained_at: '2026-12-10T21:51:18Z' }))).toBe('10 déc. 2026')
    expect(trainedAt(model('GRU', 24, {}, { trained_at: 1796939478 }))).toBe('10 déc. 2026')
    expect(trainedAt(model('GRU', 24, {}))).toBeNull()
  })
})
