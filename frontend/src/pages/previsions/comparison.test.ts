import { describe, expect, it } from 'vitest'
import type { EvaluationResponse, ModelInfo } from '../../api/types'
import { dotPlotScale, productionRows, testScores } from './comparison'

function model(modelType: string, metrics: Record<string, unknown>, windowSize = 48): ModelInfo {
  return {
    dataset: 'UCI_AIR_QUALITY',
    modelType,
    version: '3.1.1',
    variables: ['CO(GT)'],
    windowSize,
    horizons: [1, 6, 24],
    target: 'CO(GT)',
    card: { test_metrics: metrics },
  }
}

const references = { persistence: { 1: 0.51, 6: 1.38, 24: 0.79 }, same_hour_yesterday: { 1: 0.77, 6: 0.78, 24: 0.79 } }

const served = (mae: number[]) => ({
  selected_seed: 42,
  test_mae_target_by_horizon: { 1: mae[0], 6: mae[1], 24: mae[2] },
  test_rmse_target_by_horizon: { 1: mae[0] + 0.2, 6: mae[1] + 0.2, 24: mae[2] + 0.2 },
})

const seedMean = (mae: number[]) => ({
  seeds: [42, 123, 456],
  test_mae_target_by_horizon: { 1: mae[0], 6: mae[1], 24: mae[2] },
  test_rmse_target_by_horizon: { 1: mae[0] + 0.3, 6: mae[1] + 0.3, 24: mae[2] + 0.3 },
})

describe('test scores', () => {
  it('uses the 3-seed mean when every card has it', () => {
    const scores = testScores([
      model('GRU', { ...served([0.482, 0.777, 0.96]), seed_mean: seedMean([0.481, 0.779, 0.927]), references }, 24),
      model('TRANSFORMER', { ...served([0.53, 0.858, 0.791]), seed_mean: seedMean([0.52, 0.85, 0.8]) }),
      model('TRANSFORMER_MT', { ...served([0.528, 0.755, 0.806]), seed_mean: seedMean([0.5, 0.7, 0.8]) }),
    ])
    expect(scores.source).toBe('seed_mean')
    expect(scores.caption).toBe('moyenne de 3 graines (42, 123, 456)')
    expect(scores.models[0].mae[6]).toBe(0.779)
    expect(scores.models[0].servedMae[6]).toBe(0.777)
    expect(scores.models[0].rmse[1]).toBeCloseTo(0.781)
    expect(scores.references.map((r) => r.label)).toEqual(['Persistance', 'Même heure la veille'])
  })

  it('falls back to the served model for all when one card lacks the seed mean', () => {
    const scores = testScores([
      model('GRU', { ...served([0.482, 0.777, 0.96]), seed_mean: seedMean([0.481, 0.779, 0.927]) }),
      model('TRANSFORMER', served([0.53, 0.858, 0.791])),
    ])
    expect(scores.source).toBe('served')
    expect(scores.caption).toBe('modèle servi · graine 42')
    expect(scores.models[0].mae[6]).toBe(0.777)
    expect(scores.references).toEqual([])
  })

  it('ranks GRU and Transformer only, on the displayed numbers', () => {
    const scores = testScores([
      model('GRU', served([0.482, 0.777, 0.96])),
      model('TRANSFORMER', served([0.53, 0.858, 0.791])),
      model('TRANSFORMER_MT', served([0.4, 0.5, 0.6])),
    ])
    expect(scores.best).toEqual({ 1: 'GRU', 6: 'GRU', 24: 'TRANSFORMER' })
  })

  it('scales the dot plot around every value', () => {
    const scores = testScores([model('GRU', { ...served([0.482, 0.777, 0.96]), references })])
    const { domain, ticks } = dotPlotScale(scores)
    expect(domain).toEqual([0.25, 1.5])
    expect(ticks).toEqual([0.25, 0.5, 0.75, 1, 1.25, 1.5])
  })
})

describe('production rows', () => {
  const row = (modelType: string, horizonHours: number, count: number, mae: number): EvaluationResponse => ({
    modelType,
    horizonHours,
    variableCode: 'CO',
    count,
    mae,
    rmse: mae * 1.3,
    intervalCoverage: 0.9,
  })

  it('hides errors computed on fewer than 10 forecasts', () => {
    const rows = productionRows([row('GRU', 1, 40, 0.5), row('GRU', 6, 9, 0.8), row('TRANSFORMER', 24, 12, 0.9)], ['GRU', 'TRANSFORMER'], 'CO')
    expect(rows[0].mae).toEqual({ 1: 0.5, 6: null, 24: null })
    expect(rows[0].coverage[1]).toBe(0.9)
    expect(rows[1].mae[24]).toBe(0.9)
  })
})
