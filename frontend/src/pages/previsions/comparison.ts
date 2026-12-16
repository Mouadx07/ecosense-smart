import type { EvaluationResponse, ModelInfo, ModelType } from '../../api/types'
import { MODEL_ORDER } from '../../config/models'
import { formatNumber } from '../../lib/format'
import { isModelType } from '../carte/model'

export const HORIZONS = [1, 6, 24] as const
export type Horizon = (typeof HORIZONS)[number]
export type ByHorizon = Record<Horizon, number | null>

/** Below this many scored forecasts, a production error is not shown. */
export const MIN_EVALUATION_COUNT = 10

const REFERENCE_LABELS: Record<string, string> = {
  persistence: 'Persistance',
  same_hour_yesterday: 'Même heure la veille',
}

type Json = Record<string, unknown>

function asObject(value: unknown): Json | undefined {
  return value && typeof value === 'object' && !Array.isArray(value) ? (value as Json) : undefined
}

function byHorizon(value: unknown): ByHorizon {
  const source = asObject(value)
  const pick = (h: Horizon) => {
    const v = source?.[String(h)]
    return typeof v === 'number' && Number.isFinite(v) ? v : null
  }
  return { 1: pick(1), 6: pick(6), 24: pick(24) }
}

export function testMetrics(model: ModelInfo | undefined): Json | undefined {
  return asObject(model?.card?.test_metrics)
}

export interface ModelScores {
  model: ModelType
  windowSize: number
  mae: ByHorizon
  rmse: ByHorizon
  /** The served model's MAE, shown under the seed mean. */
  servedMae: ByHorizon
}

export interface ReferenceScores {
  key: string
  label: string
  mae: ByHorizon
}

export interface TestScores {
  source: 'seed_mean' | 'served'
  caption: string
  models: ModelScores[]
  references: ReferenceScores[]
  /** Lowest displayed MAE per horizon among GRU and Transformer. */
  best: Record<Horizon, ModelType | null>
}

/**
 * Same rule as the Modèles page: the 3-seed mean when every card has it, otherwise the served model,
 * never a mix of the two.
 */
export function testScores(models: ModelInfo[]): TestScores {
  const cards = MODEL_ORDER.flatMap((type) => {
    const info = models.find((m) => m.modelType.toUpperCase() === type)
    return info && isModelType(type) ? [{ type, info, metrics: testMetrics(info) }] : []
  })
  const seedMeans = cards.map((c) => asObject(c.metrics?.seed_mean))
  const useSeedMean = cards.length > 0 && seedMeans.every(Boolean)

  const scores: ModelScores[] = cards.map((c, i) => {
    const served = byHorizon(c.metrics?.test_mae_target_by_horizon)
    const source = useSeedMean ? seedMeans[i] : c.metrics
    return {
      model: c.type,
      windowSize: c.info.windowSize,
      mae: byHorizon(source?.test_mae_target_by_horizon),
      rmse: byHorizon(source?.test_rmse_target_by_horizon),
      servedMae: served,
    }
  })

  let caption: string
  if (useSeedMean) {
    const seeds = seedMeans[0]?.seeds
    const list = Array.isArray(seeds) ? seeds.join(', ') : ''
    caption = `moyenne de ${Array.isArray(seeds) ? seeds.length : 3} graines${list ? ` (${list})` : ''}`
  } else {
    const seed = cards[0]?.metrics?.selected_seed
    caption = typeof seed === 'number' ? `modèle servi · graine ${seed}` : 'modèle servi'
  }

  const referenceSource = cards.map((c) => asObject(c.metrics?.references)).find(Boolean)
  const references: ReferenceScores[] = referenceSource
    ? Object.entries(referenceSource).map(([key, value]) => ({ key, label: REFERENCE_LABELS[key] ?? key, mae: byHorizon(value) }))
    : []

  const best = { 1: null, 6: null, 24: null } as Record<Horizon, ModelType | null>
  for (const h of HORIZONS) {
    let lowest: number | null = null
    for (const s of scores) {
      if (s.model === 'TRANSFORMER_MT') continue
      const v = s.mae[h]
      if (v !== null && (lowest === null || v < lowest)) {
        lowest = v
        best[h] = s.model
      }
    }
  }

  return { source: useSeedMean ? 'seed_mean' : 'served', caption, models: scores, references, best }
}

function niceStep(raw: number): number {
  const magnitude = 10 ** Math.floor(Math.log10(raw))
  const normalized = raw / magnitude
  return (normalized <= 1 ? 1 : normalized <= 2 ? 2 : normalized <= 2.5 ? 2.5 : normalized <= 5 ? 5 : 10) * magnitude
}

/** Axis of the dot plot: every displayed MAE and reference, rounded out to a round step. */
export function dotPlotScale(scores: TestScores): { domain: [number, number]; ticks: number[] } {
  const values = [...scores.models.flatMap((s) => HORIZONS.map((h) => s.mae[h])), ...scores.references.flatMap((r) => HORIZONS.map((h) => r.mae[h]))].filter(
    (v): v is number => v !== null,
  )
  if (!values.length) return { domain: [0, 1], ticks: [0, 0.5, 1] }
  const low = Math.min(...values)
  const high = Math.max(...values)
  const step = niceStep(Math.max(high - low, 0.1) / 4)
  const min = Math.floor(low / step) * step
  const max = Math.ceil(high / step) * step
  const ticks: number[] = []
  for (let v = min; v <= max + step / 2; v += step) ticks.push(Number(v.toFixed(6)))
  return { domain: [ticks[0], ticks[ticks.length - 1]], ticks }
}

export interface ProductionRow {
  model: ModelType
  mae: ByHorizon
  rmse: ByHorizon
  coverage: ByHorizon
}

function evaluationFor(evaluation: EvaluationResponse[], model: ModelType, variable: string, horizon: number) {
  const row = evaluation.find((e) => e.modelType.toUpperCase() === model && e.variableCode === variable && e.horizonHours === horizon)
  return row && row.count >= MIN_EVALUATION_COUNT ? row : undefined
}

/** Errors measured on real observations, for the main variable; `null` while fewer than 10 forecasts are scored. */
export function productionRows(evaluation: EvaluationResponse[], models: ModelType[], variable: string): ProductionRow[] {
  return models.map((model) => {
    const pick = (read: (e: EvaluationResponse) => number | null | undefined): ByHorizon => {
      const value = (h: Horizon) => {
        const row = evaluationFor(evaluation, model, variable, h)
        const v = row ? read(row) : null
        return typeof v === 'number' ? v : null
      }
      return { 1: value(1), 6: value(6), 24: value(24) }
    }
    return { model, mae: pick((e) => e.mae), rmse: pick((e) => e.rmse), coverage: pick((e) => e.intervalCoverage) }
  })
}

export function realError(evaluation: EvaluationResponse[] | undefined, model: ModelType, variable: string, horizon: Horizon): number | null {
  return evaluation ? (evaluationFor(evaluation, model, variable, horizon)?.mae ?? null) : null
}

export function formatScore(value: number | null): string {
  return formatNumber(value, 3)
}
