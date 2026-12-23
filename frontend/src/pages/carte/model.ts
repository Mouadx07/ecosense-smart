import type { ModelInfo, ModelType, PredictionResponse, SensorDto } from '../../api/types'
import { DATASET_PHRASES, STATION_DISPLAY } from '../../config/stationDisplay'
import { formatNumber } from '../../lib/format'

export type VariableRole = 'main' | 'secondary' | 'unmeasured'

/** Prefers what the API says about the station; the display table is only a fallback. */
export function datasetOf(sensor: SensorDto): string | undefined {
  const fromApi = (sensor as SensorDto & { dataset?: string | null }).dataset
  return fromApi ? fromApi.toUpperCase() : STATION_DISPLAY[sensor.code]?.dataset
}

/** « AIRQ-01 · qualité de l'air » */
export function sensorOption(sensor: SensorDto): string {
  const phrase = DATASET_PHRASES[datasetOf(sensor) ?? '']
  return phrase ? `${sensor.code} · ${phrase}` : `${sensor.code} · ${sensor.name}`
}

/** Address of the Prévisions page for a station, on the model shown on the map when there is one. */
export function forecastLink(stationCode: string, model?: ModelType): string {
  const query = new URLSearchParams({ capteur: stationCode })
  if (model) query.set('modele', model)
  return `/previsions?${query}`
}

export function findModel(models: ModelInfo[] | undefined, dataset: string | undefined, modelType: string | undefined) {
  if (!models || !dataset || !modelType) return undefined
  return models.find((m) => m.dataset.toUpperCase() === dataset && m.modelType.toUpperCase() === modelType)
}

/** Model variables are named after the dataset columns; the sensor variable at the target's position is the main one. */
export function mainVariableOf(sensor: SensorDto, model: ModelInfo | undefined): string | undefined {
  if (!model?.target) return undefined
  const index = model.variables.indexOf(model.target)
  return index >= 0 ? sensor.variableCodes[index] : undefined
}

export function cardNumber(model: ModelInfo | undefined, key: string): number | undefined {
  const value = model?.card?.[key]
  return typeof value === 'number' && Number.isFinite(value) ? value : undefined
}

export function variableRole(sensor: SensorDto, variable: string, mainVariable: string | undefined): VariableRole {
  if (!sensor.variableCodes.includes(variable)) return 'unmeasured'
  return variable === mainVariable ? 'main' : 'secondary'
}

export interface MarkerInput {
  role: VariableRole
  probability?: number | null
  tau?: number
  /** Any « À traiter » alert on the sensor. */
  openAlert: boolean
  openEarlyWarning: boolean
}

export interface MarkerState {
  role: VariableRole
  /** Share of the circle drawn as the probability arc, or null when no arc is shown. */
  arc: number | null
  risky: boolean
  signalDot: boolean
  pulse: boolean
  chip: boolean
}

export function markerState({ role, probability, tau, openAlert, openEarlyWarning }: MarkerInput): MarkerState {
  if (role !== 'main') return { role, arc: null, risky: false, signalDot: false, pulse: false, chip: false }
  const p = typeof probability === 'number' ? Math.min(Math.max(probability, 0), 1) : null
  const risky = p !== null && tau !== undefined && p >= tau
  return { role, arc: p, risky, signalDot: risky || openAlert, pulse: openEarlyWarning, chip: risky }
}

/** Fewer decimals as values grow: 3,62 · 18,6 · 112. */
export function valueDecimals(value: number | null | undefined): number {
  if (typeof value !== 'number') return 2
  const magnitude = Math.abs(value)
  return magnitude >= 100 ? 0 : magnitude >= 10 ? 1 : 2
}

export function formatValue(value: number | null | undefined): string {
  return formatNumber(value, valueDecimals(value))
}

export function formatProbability(p: number | null | undefined): string {
  return formatNumber(p, 2)
}

export function markerAriaLabel(
  code: string,
  variable: string,
  value: number | null | undefined,
  unit: string,
  state: MarkerState,
): string {
  if (state.role === 'unmeasured') return `${code}, ${variable} non mesuré`
  const measured = typeof value === 'number' ? `${variable} ${formatValue(value)} ${unit}`.trim() : `${variable} manquant`
  const parts = [code, measured]
  if (state.role === 'secondary') parts.push('prévision secondaire')
  else if (state.arc !== null) {
    parts.push(state.risky ? 'dépassement prévu à +6 h' : 'risque faible à +6 h')
    parts.push(`probabilité ${formatProbability(state.arc)}`)
  }
  if (state.pulse) parts.push('alerte anticipée à traiter')
  return parts.join(', ')
}

export interface ForecastValue {
  horizon: number
  time: number
  value: number
  lower: number | null
  upper: number | null
}

export function forecastOf(prediction: PredictionResponse | undefined, variable: string): ForecastValue[] {
  if (!prediction) return []
  return prediction.values
    .filter((v) => v.variableCode === variable)
    .map((v) => ({
      horizon: v.horizonHours,
      time: Date.parse(v.targetTime),
      value: v.value,
      lower: v.lowerBound ?? null,
      upper: v.upperBound ?? null,
    }))
    .sort((a, b) => a.horizon - b.horizon)
}

export function isModelType(value: string | undefined): value is ModelType {
  return value === 'GRU' || value === 'TRANSFORMER' || value === 'TRANSFORMER_MT'
}
