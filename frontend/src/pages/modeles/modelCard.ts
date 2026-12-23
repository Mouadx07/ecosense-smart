import type { AlertResponse, EvaluationResponse, ModelInfo, ModelType, PredictionResponse } from '../../api/types'
import { formatNumber } from '../../lib/format'
import { HORIZONS, MIN_EVALUATION_COUNT, testMetrics, type ByHorizon, type Horizon, type ReferenceScores } from '../previsions/comparison'

type Json = Record<string, unknown>

function asObject(value: unknown): Json | undefined {
  return value && typeof value === 'object' && !Array.isArray(value) ? (value as Json) : undefined
}

function asNumber(value: unknown): number | null {
  return typeof value === 'number' && Number.isFinite(value) ? value : null
}

export function byHorizon(value: unknown): ByHorizon | null {
  const source = asObject(value)
  if (!source) return null
  return { 1: asNumber(source['1']), 6: asNumber(source['6']), 24: asNumber(source['24']) }
}

export const EMPTY_BY_HORIZON: ByHorizon = { 1: null, 6: null, 24: null }

export function metricNumber(model: ModelInfo | undefined, key: string): number | null {
  return asNumber(testMetrics(model)?.[key])
}

export function cardHorizonValue(model: ModelInfo | undefined, key: string, horizon: Horizon): number | null {
  return asNumber(asObject(model?.card?.[key])?.[String(horizon)])
}

/** Fewer decimals for variables measured in large units (sensor responses, ppm). */
export function errorDecimals(value: number | null): number {
  if (value === null) return 3
  const size = Math.abs(value)
  return size >= 100 ? 1 : size >= 10 ? 2 : 3
}

export function formatError(value: number | null): string {
  return formatNumber(value, errorDecimals(value))
}

function horizonList(horizons: Horizon[]): string {
  const parts = horizons.map((h) => `+${h} h`)
  return parts.length > 1 ? `${parts.slice(0, -1).join(', ')} et ${parts[parts.length - 1]}` : (parts[0] ?? '')
}

/** « Le Transformer fait mieux à +1 h et +6 h, le GRU à +24 h », from the numbers shown next to it. */
export function verdictSentence(gru: ByHorizon, transformer: ByHorizon): string | null {
  const gruWins: Horizon[] = []
  const transformerWins: Horizon[] = []
  for (const h of HORIZONS) {
    const g = gru[h]
    const t = transformer[h]
    if (g === null || t === null || g === t) continue
    if (t < g) transformerWins.push(h)
    else gruWins.push(h)
  }
  if (!gruWins.length && !transformerWins.length) return null
  if (!gruWins.length) return `Le Transformer fait mieux à tous les horizons (${horizonList(transformerWins)})`
  if (!transformerWins.length) return `Le GRU fait mieux à tous les horizons (${horizonList(gruWins)})`
  return gruWins.length > transformerWins.length
    ? `Le GRU fait mieux à ${horizonList(gruWins)}, le Transformer à ${horizonList(transformerWins)}`
    : `Le Transformer fait mieux à ${horizonList(transformerWins)}, le GRU à ${horizonList(gruWins)}`
}

/**
 * Where the simple baselines stand against GRU and Transformer. A baseline counts as ahead when it is at least
 * as good as the better of the two; horizons with a missing value are left out.
 */
export function baselineSentence(references: ReferenceScores[], gru: ByHorizon, transformer: ByHorizon): string | null {
  const baselineWins: Horizon[] = []
  const compared: Horizon[] = []
  let bothAhead = true
  for (const h of HORIZONS) {
    const g = gru[h]
    const t = transformer[h]
    const known = references.map((r) => r.mae[h]).filter((v): v is number => v !== null)
    if (g === null || t === null || !known.length) continue
    const lowest = Math.min(...known)
    if (lowest <= Math.min(g, t)) {
      baselineWins.push(h)
      continue
    }
    if (known.length < references.length) continue
    compared.push(h)
    if (lowest <= Math.max(g, t)) bothAhead = false
  }
  if (baselineWins.length) return `Une référence simple fait aussi bien ou mieux que les deux modèles à ${horizonList(baselineWins)}`
  if (!compared.length) return null
  const where = compared.length === HORIZONS.length ? 'à tous les horizons' : `à ${horizonList(compared)}`
  return bothAhead
    ? `Les deux modèles font mieux que les références simples ${where}`
    : `Au moins un des deux modèles fait mieux que les références simples ${where}`
}

export interface VerdictRow {
  model: ModelType
  windowSize: number
  mae: ByHorizon
}

export type Verdict =
  | {
      kind: 'same-window'
      window: number
      rows: [VerdictRow, VerdictRow]
      sentence: string | null
      /** GRU at its own tuned window, MAE at +6 h. */
      tuned: { window: number; mae6: number | null } | null
    }
  | {
      kind: 'different-windows'
      rows: [VerdictRow, VerdictRow]
      sentence: string | null
      gruWindow: number
      transformerWindow: number
      /** Validation MAE of the GRU at the Transformer's window and at its own, from the window tuning. */
      tuning: { other: number; own: number } | null
    }

/**
 * GRU vs Transformer under one protocol, from the GRU card's `window_comparison`; when the GRU was never
 * tested at the Transformer's window, the displayed scores are compared and the different windows are said.
 */
export function verdict(gru: ModelInfo | undefined, transformer: ModelInfo | undefined, gruMae: ByHorizon, transformerMae: ByHorizon): Verdict | null {
  if (!gru || !transformer) return null
  const comparison = asObject(testMetrics(gru)?.window_comparison)
  const atTransformerWindow = asObject(comparison?.[String(transformer.windowSize)])
  const atOwnWindow = asObject(comparison?.[String(gru.windowSize)])
  const sameWindowMae = byHorizon(atTransformerWindow?.test_mae_target_by_horizon)
  const transformerRow: VerdictRow = { model: 'TRANSFORMER', windowSize: transformer.windowSize, mae: transformerMae }

  if (sameWindowMae && gru.windowSize !== transformer.windowSize) {
    const gruRow: VerdictRow = { model: 'GRU', windowSize: transformer.windowSize, mae: sameWindowMae }
    const ownMae = byHorizon(atOwnWindow?.test_mae_target_by_horizon)
    return {
      kind: 'same-window',
      window: transformer.windowSize,
      rows: [gruRow, transformerRow],
      sentence: verdictSentence(sameWindowMae, transformerMae),
      tuned: { window: gru.windowSize, mae6: ownMae?.[6] ?? gruMae[6] },
    }
  }

  const gruRow: VerdictRow = { model: 'GRU', windowSize: gru.windowSize, mae: gruMae }
  if (gru.windowSize === transformer.windowSize) {
    return { kind: 'same-window', window: gru.windowSize, rows: [gruRow, transformerRow], sentence: verdictSentence(gruMae, transformerMae), tuned: null }
  }
  const other = asNumber(atTransformerWindow?.val_mae_target_tuning)
  const own = asNumber(atOwnWindow?.val_mae_target_tuning)
  return {
    kind: 'different-windows',
    rows: [gruRow, transformerRow],
    sentence: verdictSentence(gruMae, transformerMae),
    gruWindow: gru.windowSize,
    transformerWindow: transformer.windowSize,
    tuning: other !== null && own !== null ? { other, own } : null,
  }
}

/** Badge text from the horizons a model is best at: « MEILLEUR +1 H » or « MEILLEUR +1 H · +6 H ». */
export function bestBadge(best: Record<Horizon, ModelType | null>, model: ModelType): string | null {
  const horizons = HORIZONS.filter((h) => best[h] === model)
  return horizons.length ? `Meilleur ${horizons.map((h) => `+${h} h`).join(' · ')}` : null
}

export function median(values: number[]): number | null {
  if (!values.length) return null
  const sorted = [...values].sort((a, b) => a - b)
  const middle = Math.floor(sorted.length / 2)
  return sorted.length % 2 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2
}

export interface LatencySummary {
  median: number | null
  count: number
}

/** Median model latency of the most recent predictions. */
export function latencySummary(predictions: PredictionResponse[], limit = 100): LatencySummary {
  const recent = [...predictions]
    .sort((a, b) => new Date(b.createdAt ?? 0).getTime() - new Date(a.createdAt ?? 0).getTime())
    .slice(0, limit)
    .map((p) => p.latencyMs)
    .filter((v): v is number => typeof v === 'number' && Number.isFinite(v))
  return { median: median(recent), count: recent.length }
}

export interface OfflineLatency {
  single: number | null
  batchPerExample: number | null
  measuredOn: string | null
}

export function offlineLatency(model: ModelInfo | undefined): OfflineLatency | null {
  const source = asObject(testMetrics(model)?.inference_latency_ms)
  if (!source) return null
  return {
    single: asNumber(source.single),
    batchPerExample: asNumber(source.batch_per_example),
    measuredOn: typeof source.measured_on === 'string' ? source.measured_on : null,
  }
}

/** Test MAE or RMSE of every model variable, served model; null when the card has not been exported with them. */
export function variableErrors(model: ModelInfo | undefined, key: 'test_mae_by_variable' | 'test_rmse_by_variable'): Record<string, ByHorizon> | null {
  const source = asObject(testMetrics(model)?.[key])
  if (!source) return null
  const result: Record<string, ByHorizon> = {}
  for (const [name, value] of Object.entries(source)) result[name] = byHorizon(value) ?? EMPTY_BY_HORIZON
  return result
}

export interface Coverage {
  ratio: number | null
  count: number
}

/** Interval coverage of the target over every model and horizon of the variable, weighted by scored forecasts. */
export function coverageOf(evaluation: EvaluationResponse[], variable: string | undefined): Coverage {
  let covered = 0
  let count = 0
  for (const row of evaluation) {
    if (row.variableCode !== variable || typeof row.intervalCoverage !== 'number') continue
    covered += row.intervalCoverage * row.count
    count += row.count
  }
  return { ratio: count >= MIN_EVALUATION_COUNT ? covered / count : null, count }
}

function timeOf(value: string | undefined | null): number {
  return value ? new Date(value).getTime() : 0
}

/** Most recent MODEL_DRIFT alert among the given sensors. */
export function latestDrift(alerts: AlertResponse[], sensorIds: Set<string>): AlertResponse | undefined {
  return alerts
    .filter((a) => a.type === 'MODEL_DRIFT' && sensorIds.has(a.sensorId) && typeof a.driftRatio === 'number')
    .sort((a, b) => timeOf(b.raisedAt ?? b.eventTime) - timeOf(a.raisedAt ?? a.eventTime))[0]
}

/** Relative gap between the live and the test error: +7 % when production does worse. */
export function relativeGap(live: number | null, test: number | null): number | null {
  if (live === null || test === null || test === 0) return null
  return (live - test) / test
}

const SHORT_DATE = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' })

/** Training date of the card: ISO text or epoch seconds, depending on how the service serialised it. */
export function trainedAt(model: ModelInfo | undefined): string | null {
  const raw = model?.card?.trained_at ?? testMetrics(model)?.trained_at
  let date: Date | null = null
  if (typeof raw === 'string') date = new Date(raw)
  else if (typeof raw === 'number') date = new Date(raw < 1e12 ? raw * 1000 : raw)
  return date && !Number.isNaN(date.getTime()) ? SHORT_DATE.format(date) : null
}
