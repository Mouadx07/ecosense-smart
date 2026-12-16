import type { ReactNode } from 'react'
import type { AlertResponse, AlertRuleResponse, MeasurementResponse, StatusChangeDto } from '../../api/types'
import { DATA_TIME_ZONE } from '../../config/stationDisplay'
import { formatNumber, formatTime, formatUnit } from '../../lib/format'
import { alertStatusLabel, severityLabel } from '../../lib/labels'
import { Button, Panel, type ObservedPoint } from '../../ui'
import { formatValue } from '../carte/model'
import { HOUR } from '../carte/useCarteData'
import { AlertChart, type PredictedMark } from './AlertChart'
import { OUTLIER_HORIZON, PREDICTION_HORIZON, alertKind, alertTitle, modelWord, sortedHistory } from './alertText'
import { useEventWindow } from './useAlertesData'
import './AlertDetail.css'

interface AlertDetailProps {
  alert: AlertResponse
  sensorCode: string | undefined
  unit: string | null | undefined
  rule: AlertRuleResponse | undefined
  canAcknowledge: boolean
  technical: boolean
  onAcknowledge: () => void
  acknowledging: boolean
  acknowledgeError: string | undefined
}

interface Cell {
  label: string
  value: string
  unit?: string
  note?: string
  signal?: boolean
}

const time = (value: string | number | undefined) => (value === undefined ? '—' : formatTime(value))
const dataTime = (value: string | number | undefined) => (value === undefined ? '—' : formatTime(value, DATA_TIME_ZONE))

function signed(value: number | null | undefined): string {
  if (value == null) return '—'
  return `${value > 0 ? '+' : value < 0 ? '−' : ''}${formatValue(Math.abs(value))}`
}

/** Hourly series of the alert's variable, oldest first. */
function seriesOf(rows: MeasurementResponse[] | undefined, variable: string | undefined): ObservedPoint[] {
  if (!rows || !variable) return []
  return rows
    .filter((r) => r.variableCode === variable)
    .map((r) => ({ time: new Date(r.time as string).getTime(), value: r.quality === 'VALID' && r.value != null ? r.value : null }))
    .sort((a, b) => a.time - b.time)
}

function predictedMark(alert: AlertResponse, eventTime: number): PredictedMark | undefined {
  if (alert.predictedValue == null) return undefined
  const horizon = alert.type === 'OUTLIER' ? OUTLIER_HORIZON : PREDICTION_HORIZON
  return { time: eventTime, value: alert.predictedValue, horizon }
}

function cellsOf(alert: AlertResponse, rule: AlertRuleResponse | undefined, current: number | null | undefined, unit: string): Cell[] {
  const threshold = alert.thresholdValue
  switch (alert.type) {
    case 'EARLY_WARNING': {
      const tau = rule?.probabilityMin
      return [
        { label: 'Mesure actuelle', value: formatValue(current), unit },
        {
          label: `Prévu à +${PREDICTION_HORIZON} h`,
          value: formatValue(alert.predictedValue),
          unit,
          signal: alert.predictedValue != null && threshold != null && alert.predictedValue > threshold,
        },
        { label: 'Seuil', value: formatValue(threshold), unit },
        { label: 'Probabilité', value: formatNumber(alert.probability, 2), note: tau != null ? `≥ ${formatNumber(tau, 2)}` : undefined },
      ]
    }
    case 'THRESHOLD': {
      const predicted = alert.source === 'PREDICTION'
      const value = predicted ? alert.predictedValue : alert.observedValue
      return [
        { label: predicted ? `Prévu à +${PREDICTION_HORIZON} h` : 'Mesure', value: formatValue(value), unit, signal: true },
        { label: 'Seuil', value: formatValue(threshold), unit },
        { label: 'Écart au seuil', value: value != null && threshold != null ? signed(value - threshold) : '—', unit },
        { label: predicted ? 'Échéance' : 'Mesurée à', value: dataTime(alert.eventTime) },
      ]
    }
    case 'OUTLIER':
      return [
        { label: 'Mesure', value: formatValue(alert.observedValue), unit },
        { label: `Prévu à +${OUTLIER_HORIZON} h`, value: formatValue(alert.predictedValue), unit },
        { label: 'Écart', value: signed(alert.residual), unit, signal: true },
        {
          label: 'Écart toléré',
          value: threshold != null ? `± ${formatValue(threshold)}` : '—',
          unit,
          note: rule?.sigmaFactor ? `${formatNumber(rule.sigmaFactor, 0)} σ` : undefined,
        },
      ]
    case 'MODEL_DRIFT':
      return [
        { label: 'Ratio', value: `×${formatNumber(alert.driftRatio, 2)}`, signal: true, note: 'erreur / normale' },
        { label: 'Limite', value: threshold != null ? `×${formatNumber(threshold, 2)}` : '—' },
        { label: 'Modèle', value: modelWord(alert.modelType) ?? '—' },
        { label: 'Fenêtre', value: rule?.driftWindowHours ? `${rule.driftWindowHours} h` : '—' },
      ]
    default:
      return []
  }
}

function sourceText(alert: AlertResponse): string {
  if (alert.type === 'MODEL_DRIFT') return 'suivi des erreurs'
  if (alert.source === 'PREDICTION') {
    const model = modelWord(alert.modelType)
    return model ? `prévision ${model}` : 'prévision'
  }
  return 'mesure'
}

interface Step {
  key: string
  title: string
  detail: ReactNode
  dot: 'raised' | 'acknowledged' | 'resolved' | 'pending'
}

function stepOf(alert: AlertResponse, change: StatusChangeDto, index: number): Step {
  const at = time(change.changedAt)
  switch (change.status) {
    case 'OPEN':
      return { key: `${index}`, title: 'Alerte levée', detail: `${at} · ${sourceText(alert)}`, dot: 'raised' }
    case 'ACKNOWLEDGED':
      return {
        key: `${index}`,
        title: 'Acquittée',
        detail: [at, `par ${change.changedBy}`, change.comment].filter(Boolean).join(' · '),
        dot: 'acknowledged',
      }
    default:
      return { key: `${index}`, title: 'Clôturée', detail: [at, change.comment].filter(Boolean).join(' · '), dot: 'resolved' }
  }
}

function stepsOf(alert: AlertResponse): Step[] {
  const history = sortedHistory(alert.history)
  const steps = history.map((change, i) => stepOf(alert, change, i))
  if (!history.some((h) => h.status === 'OPEN')) {
    steps.unshift({ key: 'raised', title: 'Alerte levée', detail: `${time(alert.raisedAt)} · ${sourceText(alert)}`, dot: 'raised' })
  }
  if (alert.type === 'EARLY_WARNING' && alert.status !== 'RESOLVED') {
    steps.push({
      key: 'pending',
      title: `Vérification à ${dataTime(alert.eventTime)}`,
      detail: 'dépassement confirmé ou non, puis clôture automatique',
      dot: 'pending',
    })
  }
  return steps
}

export function AlertDetail({
  alert,
  sensorCode,
  unit,
  rule,
  canAcknowledge,
  technical,
  onAcknowledge,
  acknowledging,
  acknowledgeError,
}: AlertDetailProps) {
  const windowQuery = useEventWindow(alert.variableCode ? alert.sensorId : undefined, alert.eventTime)
  const series = seriesOf(windowQuery.data, alert.variableCode)

  const eventTime = alert.eventTime ? new Date(alert.eventTime).getTime() : undefined
  const fromPrediction = alert.source === 'PREDICTION'
  const reference = eventTime === undefined ? undefined : fromPrediction ? eventTime - PREDICTION_HORIZON * HOUR : eventTime
  const predicted = eventTime === undefined ? undefined : predictedMark(alert, eventTime)
  const showsThreshold = alert.type === 'THRESHOLD' || alert.type === 'EARLY_WARNING'
  const threshold = showsThreshold && alert.thresholdValue != null ? alert.thresholdValue : undefined
  const current = reference === undefined ? undefined : [...series].reverse().find((p) => p.value !== null && p.time <= reference)?.value

  const shownUnit = formatUnit(unit)
  const cells = cellsOf(alert, rule, current, shownUnit)
  const open = alert.status === 'OPEN'
  const meta = [
    sensorCode ?? '—',
    alert.eventTime ? `${fromPrediction ? 'échéance' : 'mesurée à'} ${dataTime(alert.eventTime)}` : undefined,
    rule ? `règle « ${rule.name} »` : undefined,
  ].filter(Boolean)

  return (
    <Panel
      className="alert-detail"
      predicted={alert.type === 'EARLY_WARNING'}
      aria-label="Détail de l'alerte"
      role="region"
    >
      <div className="alert-detail__head">
        <span className={open ? 'alert-detail__label is-signal' : 'alert-detail__label'}>
          {alertKind(alert).split(' ')[0]} · {alertStatusLabel(alert.status)}
        </span>
        <h2>{alertTitle(alert)}</h2>
        <span className="alert-detail__meta">{meta.join(' · ')}</span>
        <span className="alert-detail__severity">Sévérité : {severityLabel(alert.severity)}</span>
      </div>

      {reference !== undefined && alert.variableCode ? (
        <AlertChart
          observed={series}
          reference={reference}
          predicted={predicted}
          threshold={threshold}
          label={`${alert.variableCode} mesuré autour de l'événement${predicted ? ', puis prévu' : ''}${threshold !== undefined ? ', avec le seuil' : ''}`}
        />
      ) : null}

      {cells.length ? (
        <div className="alert-detail__grid">
          {cells.map((cell) => (
            <div key={cell.label} className="alert-detail__cell">
              <span className="alert-detail__cell-label">{cell.label}</span>
              <span className={cell.signal ? 'alert-detail__cell-value is-signal' : 'alert-detail__cell-value'}>
                {cell.value}
                {cell.unit && cell.value !== '—' ? <small> {cell.unit}</small> : null}
                {cell.note ? <small> {cell.note}</small> : null}
              </span>
            </div>
          ))}
        </div>
      ) : null}

      <ol className="alert-detail__timeline" aria-label="Historique">
        {stepsOf(alert).map((step) => (
          <li key={step.key} className={`alert-detail__step alert-detail__step--${step.dot}`}>
            <span className="alert-detail__rail" aria-hidden>
              <span className="alert-detail__dot" />
              <span className="alert-detail__line" />
            </span>
            <span className="alert-detail__step-text">
              <span className="alert-detail__step-title">{step.title}</span>
              <span className="alert-detail__step-detail">{step.detail}</span>
            </span>
          </li>
        ))}
      </ol>

      {technical ? (
        <dl className="alert-detail__tech">
          <dt>Type</dt>
          <dd>{alert.type ?? '—'}</dd>
          <dt>Source</dt>
          <dd>{alert.source ?? '—'}</dd>
          <dt>Identifiant</dt>
          <dd>{alert.id}</dd>
          <dt>Règle</dt>
          <dd>{alert.ruleId ?? '—'}</dd>
          <dt>Capteur</dt>
          <dd>{alert.sensorId ?? '—'}</dd>
          {alert.modelType ? (
            <>
              <dt>Modèle</dt>
              <dd>{alert.modelType}</dd>
            </>
          ) : null}
        </dl>
      ) : null}

      {canAcknowledge && open ? (
        <Button variant="primary" className="alert-detail__ack" disabled={acknowledging} onClick={onAcknowledge}>
          {acknowledging ? 'Acquittement…' : 'Acquitter'}
        </Button>
      ) : null}
      {acknowledgeError ? (
        <p className="alert-detail__error" role="alert">
          {acknowledgeError}
        </p>
      ) : null}
    </Panel>
  )
}
