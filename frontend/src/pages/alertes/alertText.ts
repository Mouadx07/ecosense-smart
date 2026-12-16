import type { AlertResponse, AlertRuleResponse, StatusChangeDto } from '../../api/types'
import { formatDate, formatNumber, formatPercent, formatUnit } from '../../lib/format'
import { alertTypeLabel } from '../../lib/labels'
import { formatValue } from '../carte/model'

/** Early warnings and forecast thresholds look 6 h ahead. */
export const PREDICTION_HORIZON = 6
export const OUTLIER_HORIZON = 1
/** Comment written by the alert service when an early warning came true. */
export const CONFIRMED_COMMENT = 'dépassement confirmé'

export type StatusFilter = 'OPEN' | 'ACKNOWLEDGED' | 'RESOLVED' | 'ALL'

/** `?statut=` values. */
export const STATUS_FILTERS: { value: StatusFilter; param: string; label: string; empty: string }[] = [
  { value: 'OPEN', param: 'a-traiter', label: 'À traiter', empty: 'Aucune alerte à traiter' },
  { value: 'ACKNOWLEDGED', param: 'acquittees', label: 'Acquittées', empty: 'Aucune alerte acquittée' },
  { value: 'RESOLVED', param: 'resolues', label: 'Résolues', empty: 'Aucune alerte résolue' },
  { value: 'ALL', param: 'toutes', label: 'Toutes', empty: 'Aucune alerte' },
]

export function statusFilterOf(param: string | null): StatusFilter {
  return STATUS_FILTERS.find((f) => f.param === param)?.value ?? 'OPEN'
}

const MODEL_WORDS: Record<string, string> = {
  GRU: 'GRU',
  TRANSFORMER: 'Transformer',
  TRANSFORMER_MT: 'multitâche',
}

export function modelWord(modelType: string | null | undefined): string | undefined {
  return modelType ? (MODEL_WORDS[modelType] ?? modelType) : undefined
}

const fromPrediction = (alert: AlertResponse) => alert.source === 'PREDICTION'

/** « Anticipée », « Seuil sur mesure »… */
export function alertKind(alert: AlertResponse): string {
  switch (alert.type) {
    case 'EARLY_WARNING':
      return 'Anticipée'
    case 'THRESHOLD':
      return fromPrediction(alert) ? `Seuil sur prévision +${PREDICTION_HORIZON} h` : 'Seuil sur mesure'
    case 'OUTLIER':
      return 'Anomalie'
    case 'MODEL_DRIFT':
      return 'Dérive de modèle'
    default:
      return alertTypeLabel(alert.type)
  }
}

/** A plain sentence: « CO au-dessus du seuil dans ~6 h ». */
export function alertTitle(alert: AlertResponse): string {
  const variable = alert.variableCode ?? 'Mesure'
  switch (alert.type) {
    case 'EARLY_WARNING':
      return `${variable} au-dessus du seuil dans ~${PREDICTION_HORIZON} h`
    case 'THRESHOLD':
      return fromPrediction(alert) ? `${variable} prévue au-dessus du seuil` : `${variable} au-dessus du seuil`
    case 'OUTLIER':
      return `${variable} anormalement ${(alert.residual ?? 0) < 0 ? 'bas' : 'haut'}`
    case 'MODEL_DRIFT': {
      const model = modelWord(alert.modelType) ?? 'modèle'
      return `Erreur du ${model} ${formatNumber(alert.driftRatio, 1)} fois la normale`
    }
    default:
      return alertTypeLabel(alert.type)
  }
}

/** |residual| in residual sigmas; the rule's threshold is sigmaFactor × sigma. */
export function outlierSigmas(alert: AlertResponse, rule: AlertRuleResponse | undefined): number | undefined {
  const factor = rule?.sigmaFactor
  if (alert.residual == null || alert.thresholdValue == null || !factor) return undefined
  const sigma = alert.thresholdValue / factor
  return sigma > 0 ? Math.abs(alert.residual) / sigma : undefined
}

/** « Anticipée · AIRQ-01 · multitâche » */
export function alertSubtitle(alert: AlertResponse, sensorCode: string | undefined, rule?: AlertRuleResponse): string {
  const parts = [alertKind(alert), sensorCode ?? '—']
  if (alert.type === 'EARLY_WARNING') {
    const model = modelWord(alert.modelType)
    if (model) parts.push(model)
  } else if (alert.type === 'OUTLIER') {
    const sigmas = outlierSigmas(alert, rule)
    if (sigmas !== undefined) parts.push(`écart ${formatNumber(sigmas, 1)} σ`)
  } else if (alert.type === 'MODEL_DRIFT' && rule?.driftWindowHours) {
    parts.push(`${rule.driftWindowHours} h`)
  }
  return parts.join(' · ')
}

export function withUnit(text: string, unit: string | null | undefined): string {
  const shown = formatUnit(unit)
  return shown && text !== '—' ? `${text} ${shown}` : text
}

/** The value that triggered the alert: `p 0,72`, `×1,6`, `168 µg/m³`. */
export function alertValue(alert: AlertResponse, unit: string | null | undefined): string {
  switch (alert.type) {
    case 'EARLY_WARNING':
      return `p ${formatNumber(alert.probability, 2)}`
    case 'MODEL_DRIFT':
      return `×${formatNumber(alert.driftRatio, 1)}`
    default: {
      const value = fromPrediction(alert) ? alert.predictedValue : (alert.observedValue ?? alert.predictedValue)
      return withUnit(formatValue(value), unit)
    }
  }
}

function timeOf(value: string | undefined): number {
  return value ? new Date(value).getTime() : 0
}

/** One entry per id, newest first. During a status change an alert can be in two lists: the longer history wins. */
export function mergeAlerts(...lists: (AlertResponse[] | undefined)[]): AlertResponse[] {
  const byId = new Map<string, AlertResponse>()
  for (const list of lists) {
    for (const alert of list ?? []) {
      const known = byId.get(alert.id)
      if (!known || (alert.history?.length ?? 0) > (known.history?.length ?? 0)) byId.set(alert.id, alert)
    }
  }
  return [...byId.values()].sort((a, b) => timeOf(b.raisedAt) - timeOf(a.raisedAt))
}

export function raisedSince(alerts: AlertResponse[], since: number): number {
  return alerts.filter((a) => timeOf(a.raisedAt) >= since).length
}

export interface ConfirmedStats {
  confirmed: number
  total: number
  text: string
}

/** Resolved early warnings whose check found the exceedance. */
export function confirmedEarlyWarnings(resolved: AlertResponse[]): ConfirmedStats {
  const warnings = resolved.filter((a) => a.type === 'EARLY_WARNING')
  const confirmed = warnings.filter((a) => a.history?.some((h) => h.comment?.includes(CONFIRMED_COMMENT))).length
  const total = warnings.length
  return { confirmed, total, text: total ? formatPercent(confirmed / total) : '—' }
}

function dayKey(time: number): string {
  const d = new Date(time)
  return `${d.getFullYear()}-${d.getMonth()}-${d.getDate()}`
}

export function dayLabel(time: number, now: number): string {
  if (dayKey(time) === dayKey(now)) return "Aujourd'hui"
  const yesterday = new Date(now)
  yesterday.setDate(yesterday.getDate() - 1)
  if (dayKey(time) === dayKey(yesterday.getTime())) return 'Hier'
  return formatDate(time)
}

export interface DayGroup {
  label: string
  alerts: AlertResponse[]
}

/** Alerts already sorted newest first, grouped by the local day they were raised. */
export function groupByDay(alerts: AlertResponse[], now: number): DayGroup[] {
  const groups: DayGroup[] = []
  let lastKey = ''
  for (const alert of alerts) {
    const time = timeOf(alert.raisedAt)
    const key = dayKey(time)
    if (key !== lastKey) {
      groups.push({ label: dayLabel(time, now), alerts: [] })
      lastKey = key
    }
    groups[groups.length - 1].alerts.push(alert)
  }
  return groups
}

export function sortedHistory(history: StatusChangeDto[] | undefined): StatusChangeDto[] {
  return [...(history ?? [])].sort((a, b) => timeOf(a.changedAt) - timeOf(b.changedAt))
}
