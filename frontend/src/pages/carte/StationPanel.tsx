import { Link } from 'react-router'
import { X } from 'lucide-react'
import type { AlertResponse, EvaluationResponse, ModelType, PredictionResponse, SensorDto } from '../../api/types'
import { DATA_TIME_ZONE, MAIN_VARIABLE_PHRASES } from '../../config/stationDisplay'
import { MODEL_ORDER } from '../../config/models'
import { formatDateHour, formatLatency, formatNumber, formatRelative } from '../../lib/format'
import { modelTypeLabel } from '../../lib/labels'
import { Panel, Segmented, useTechView } from '../../ui'
import { forecastLink, forecastOf, formatProbability, formatValue, valueDecimals, type VariableRole } from './model'
import { PanelChart } from './PanelChart'
import { HOUR, type ObservationRow, type SeriesPoint } from './useCarteData'
import './StationPanel.css'

const MIN_EVALUATION_POINTS = 10

function formatClock(value: string): string {
  return new Intl.DateTimeFormat('fr-FR', { hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23' }).format(
    new Date(value),
  )
}

function signed(value: number, decimals: number): string {
  return `${value > 0 ? '+' : value < 0 ? '−' : ''}${formatNumber(Math.abs(value), decimals)}`
}

interface StationPanelProps {
  sensor: SensorDto
  datasetLabel: string
  latestTime: number | undefined
  variable: string
  role: Exclude<VariableRole, 'unmeasured'>
  mainVariable: string | undefined
  unitOf: (code: string) => string
  series: SeriesPoint[]
  latestRow: ObservationRow | undefined
  prediction: PredictionResponse | null | undefined
  threshold?: number
  tau?: number
  earlyWarning?: AlertResponse
  model: ModelType | undefined
  modelIsDefault: boolean
  onModelChange: (model: ModelType) => void
  onModelReset: () => void
  evaluation?: EvaluationResponse
  updatedAt: number
  now: number
  onClose: () => void
}

export function StationPanel(props: StationPanelProps) {
  const { sensor, variable, role, series, latestRow, prediction, threshold, tau, unitOf, latestTime } = props
  const { enabled: technical } = useTechView()
  const main = role === 'main'
  const unit = unitOf(variable)
  const value = latestRow?.values[variable] ?? null
  const decimals = valueDecimals(value)
  const forecast = forecastOf(prediction ?? undefined, variable)

  const threeHoursAgo = latestTime === undefined ? undefined : series.find((p) => p.time === latestTime - 3 * HOUR)?.value
  const change = value !== null && typeof threeHoursAgo === 'number' ? value - threeHoursAgo : null
  const changeSignal =
    main &&
    threshold !== undefined &&
    value !== null &&
    (value > threshold || (change !== null && change > 0 && value >= threshold * 0.9))

  const p = main ? prediction?.exceedanceProbability : undefined
  const risky = typeof p === 'number' && tau !== undefined && p >= tau
  const mainPhrase = props.mainVariable ? MAIN_VARIABLE_PHRASES[props.mainVariable] ?? props.mainVariable : 'sa variable principale'

  const others = sensor.variableCodes.filter((code) => code !== variable).slice(0, 4)
  const evaluation = !main && props.evaluation && props.evaluation.count >= MIN_EVALUATION_POINTS ? props.evaluation : undefined

  return (
    <Panel floating className="station-panel" aria-label={`Station ${sensor.code}`} role="region">
      <div className="station-panel__head">
        <div className="station-panel__title">
          <span className="station-panel__code">{sensor.code}</span>
          <span className="station-panel__source">
            {props.datasetLabel}
            {latestTime !== undefined ? ` · rejeu du ${formatDateHour(latestTime, DATA_TIME_ZONE)}` : null}
          </span>
        </div>
        <button type="button" className="station-panel__close" aria-label="Fermer le panneau" onClick={props.onClose}>
          <X size={16} strokeWidth={1.8} aria-hidden />
        </button>
      </div>

      <div className="station-panel__now">
        <div className="station-panel__now-value">
          <span className="station-panel__label">{variable} · maintenant</span>
          <span className="station-panel__big">{value === null ? 'manquant' : formatNumber(value, decimals)}</span>
        </div>
        <div className="station-panel__now-meta">
          <span className="station-panel__label">{unit}</span>
          {change !== null ? (
            <span className={changeSignal ? 'station-panel__change is-signal' : 'station-panel__change'}>
              {signed(change, decimals)} en 3 h
            </span>
          ) : null}
        </div>
      </div>

      {main ? (
        <div className={risky ? 'risk-block risk-block--signal' : 'risk-block'} role="status">
          <div className="risk-block__line">
            <span>
              {risky ? 'Dépassement probable à +6 h' : typeof p === 'number' ? 'Risque à +6 h : faible' : 'Risque à +6 h : pas encore de prévision'}
            </span>
            <span className="risk-block__p">p = {formatProbability(p)}</span>
          </div>
          <div className="risk-block__bar">
            <span className="risk-block__fill" style={{ width: `${Math.min(Math.max(p ?? 0, 0), 1) * 100}%` }} />
            {tau !== undefined ? <span className="risk-block__tick" style={{ left: `${tau * 100}%` }} /> : null}
          </div>
          <span className="risk-block__caption">
            seuil de décision {formatNumber(tau, 2)}
            {props.earlyWarning ? ` · alerte anticipée levée à ${formatClock(props.earlyWarning.raisedAt)}` : null}
          </span>
        </div>
      ) : (
        <p className="station-panel__note">
          Prévision secondaire : le modèle est optimisé pour {mainPhrase} ; pas d'intervalle ni de seuil pour cette variable.
          {evaluation ? (
            <span className="station-panel__evaluation">
              Erreur réelle à +6 h : {formatValue(evaluation.mae)} {unit} (n = {evaluation.count})
            </span>
          ) : null}
        </p>
      )}

      <div className="station-panel__forecast">
        <div className="station-panel__forecast-head">
          <span>{main ? 'Prévision · intervalle 90 %' : 'Prévision secondaire'}</span>
          <span className="station-panel__mono">−24 h → +24 h</span>
        </div>
        {latestTime !== undefined ? (
          <PanelChart
            main={main}
            observed={series}
            forecast={forecast}
            now={latestTime}
            threshold={threshold}
            label={`${variable} mesuré sur 24 h puis prévu à +1, +6 et +24 h`}
          />
        ) : null}
        {forecast.length ? (
          <div className="station-panel__cells">
            {forecast.map((point) => {
              const above = main && threshold !== undefined && point.horizon === 6 && point.value > threshold
              const half = main && point.lower !== null && point.upper !== null ? (point.upper - point.lower) / 2 : null
              return (
                <div key={point.horizon} className={above ? 'forecast-cell is-signal' : 'forecast-cell'}>
                  <span className="forecast-cell__horizon">+{point.horizon} H</span>
                  <span className="forecast-cell__value">{formatNumber(point.value, valueDecimals(point.value))}</span>
                  {half !== null ? <span className="forecast-cell__half">± {formatNumber(half, valueDecimals(point.value))}</span> : null}
                </div>
              )
            })}
          </div>
        ) : (
          <p className="station-panel__empty">Aucune prévision de ce modèle pour cette station.</p>
        )}
      </div>

      <div className="station-panel__model">
        <div className="station-panel__model-head">
          <span>
            {!props.modelIsDefault ? 'Modèle choisi' : props.model ? 'Modèle de la dernière prévision planifiée' : 'Aucune prévision planifiée pour le moment'}
          </span>
          {!props.modelIsDefault ? (
            <button type="button" className="station-panel__link-button" onClick={props.onModelReset}>
              Revenir à la dernière prévision
            </button>
          ) : null}
        </div>
        <Segmented<ModelType | ''>
          label="Modèle affiché"
          value={props.model ?? ''}
          onChange={(m) => m && props.onModelChange(m)}
          options={MODEL_ORDER.map((m) => ({ value: m, label: modelTypeLabel(m) }))}
        />
      </div>

      {others.length ? (
        <div className="station-panel__others">
          {others.map((code) => {
            const other = latestRow?.values[code]
            return (
              <div key={code} className="station-panel__other">
                <span className="station-panel__label">{code}</span>
                {typeof other === 'number' ? (
                  <span className="station-panel__mono">
                    {formatValue(other)} <span className="station-panel__unit">{unitOf(code)}</span>
                  </span>
                ) : (
                  <span className="station-panel__missing">manquant</span>
                )}
              </div>
            )
          })}
        </div>
      ) : null}

      <div className="station-panel__foot">
        <span className="station-panel__updated">
          {technical && prediction
            ? `prévision ${prediction.id.slice(0, 8)} · ${formatLatency(prediction.latencyMs)}`
            : `Mis à jour ${formatRelative(props.updatedAt, props.now)}`}
        </span>
        <Link to={forecastLink(sensor.code, props.model)} className="station-panel__more">
          Analyse complète →
        </Link>
      </div>
    </Panel>
  )
}
