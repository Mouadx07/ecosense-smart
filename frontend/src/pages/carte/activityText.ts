import type { ActivityEvent } from '../../api/types'
import { formatNumber } from '../../lib/format'
import { ACTIVITY_LABELS, alertTypeLabel } from '../../lib/labels'

function alertDetail(event: ActivityEvent): string {
  const variable = event.variableCode ?? ''
  switch (event.alertType) {
    case 'EARLY_WARNING':
      return `${variable} au-dessus du seuil dans ~6 h`
    case 'THRESHOLD':
      return `${variable} au-dessus du seuil`
    case 'OUTLIER':
      return `${variable} : écart inhabituel à la prévision`
    case 'MODEL_DRIFT':
      return event.modelType ? `${event.modelType} · erreur en hausse` : 'erreur en hausse'
    default:
      return variable
  }
}

export interface FeedRow {
  label: string
  detail: string
  signal: boolean
}

export function plainRow(event: ActivityEvent, station: string): FeedRow {
  if (event.type === 'OBSERVATION') {
    const count = event.valueCount
    return { label: ACTIVITY_LABELS.OBSERVATION, detail: count ? `${station} · ${count} variables` : station, signal: false }
  }
  if (event.type === 'PREDICTION') return { label: ACTIVITY_LABELS.PREDICTION, detail: station, signal: false }
  return {
    label: alertTypeLabel(event.alertType),
    detail: `${station} · ${alertDetail(event)}`,
    signal: event.alertType !== 'MODEL_DRIFT',
  }
}

export function technicalDetail(event: ActivityEvent, station: string): string {
  if (event.type === 'OBSERVATION') return `${station} · ${event.valueCount ?? '—'} valeurs`
  if (event.type === 'PREDICTION') {
    const p = event.exceedanceProbability
    return `${station} · ${event.modelType ?? '—'}${typeof p === 'number' ? ` · p=${formatNumber(p, 2)}` : ''}`
  }
  const value = event.alertType === 'EARLY_WARNING' && typeof event.value === 'number' ? ` p=${formatNumber(event.value, 2)}` : ''
  return `${station} · ${event.alertType ?? ''}${value}`
}

