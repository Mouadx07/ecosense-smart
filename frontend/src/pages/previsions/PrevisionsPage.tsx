import { useMemo } from 'react'
import { Link, useSearchParams } from 'react-router'
import { ApiError } from '../../api/client'
import type { ModelType, VariableDto } from '../../api/types'
import { useAuth } from '../../auth/authContext'
import { MODEL_ORDER, MODELS } from '../../config/models'
import { MAIN_VARIABLE_NAMES, MAIN_VARIABLE_PHRASES, THRESHOLD_NOTES } from '../../config/stationDisplay'
import { formatNumber, formatUnit } from '../../lib/format'
import { useOpenAlerts } from '../../lib/useOpenAlerts'
import {
  Button,
  ForecastChart,
  ModelName,
  PageHeader,
  Panel,
  Segmented,
  SignalBanner,
  TechSwitch,
  useTechView,
  type SegmentedOption,
} from '../../ui'
import {
  cardNumber,
  datasetOf,
  findModel,
  forecastOf,
  isModelType,
  mainVariableOf,
  sensorOption,
  valueDecimals,
} from '../carte/model'
import { HOUR, useLatestObservations, useLatestPredictions, useModels, useSensors, useSeries, useVariables } from '../carte/useCarteData'
import { ComparisonPanel } from './ComparisonPanel'
import { productionRows, realError, testScores } from './comparison'
import { ForecastTiles } from './ForecastTiles'
import { OtherVariables, type OtherVariable } from './OtherVariables'
import { useEvaluation, useLatestPrediction, useRunPrediction } from './usePrevisionsData'
import './PrevisionsPage.css'

const PREDICTION_TOPIC = 'prediction.created'

function horizonList(horizons: number[]): string {
  const parts = horizons.map((h) => `+${h} h`)
  return parts.length > 1 ? `${parts.slice(0, -1).join(', ')} et ${parts[parts.length - 1]}` : (parts[0] ?? '')
}

function ErrorPanel({ error, technical }: { error: unknown; technical: boolean }) {
  const status = error instanceof ApiError ? error.status : undefined
  const message = error instanceof Error ? error.message : 'Une erreur est survenue'
  return (
    <Panel className="previsions__error" role="alert">
      <strong>{message}</strong>
      <span>
        {status === 503
          ? 'Le service de prévision ne répond pas. Réessayez dans un instant.'
          : status === 422
            ? 'La fenêtre d’entrée contient trop de mesures manquantes.'
            : 'Réessayez plus tard.'}
        {technical && error instanceof ApiError ? ` · HTTP ${error.status}${error.body?.message ? ` · ${error.body.message}` : ''}` : ''}
      </span>
    </Panel>
  )
}

export function PrevisionsPage() {
  const [params, setParams] = useSearchParams()
  const { enabled: technical } = useTechView()
  const { hasRole } = useAuth()
  const analyst = hasRole('ANALYST')

  const sensorsQuery = useSensors()
  const variablesQuery = useVariables()
  const modelsQuery = useModels()
  const sensors = useMemo(() => [...(sensorsQuery.data ?? [])].sort((a, b) => a.code.localeCompare(b.code)), [sensorsQuery.data])
  const sensor = sensors.find((s) => s.code === params.get('capteur')) ?? sensors[0]
  const sensorList = useMemo(() => (sensor ? [sensor] : []), [sensor])
  const dataset = sensor ? datasetOf(sensor) : undefined

  const datasetModels = useMemo(
    () => (modelsQuery.data ?? []).filter((m) => m.dataset.toUpperCase() === dataset),
    [modelsQuery.data, dataset],
  )
  const available = MODEL_ORDER.filter((type) => datasetModels.some((m) => m.modelType.toUpperCase() === type))

  const latestAny = useLatestPredictions(sensorList).get(sensor?.id ?? '')
  const requested = params.get('modele')?.toUpperCase()
  const fallback = latestAny?.modelType?.toUpperCase()
  const model: ModelType = isModelType(requested) ? requested : isModelType(fallback) ? fallback : 'TRANSFORMER'
  const info = findModel(modelsQuery.data, dataset, model)

  const variables = useMemo(() => {
    const map = new Map<string, VariableDto>()
    for (const v of variablesQuery.data ?? []) map.set(v.code, v)
    return map
  }, [variablesQuery.data])

  const mainVariable = sensor ? mainVariableOf(sensor, info) : undefined
  const mainInfo = mainVariable ? variables.get(mainVariable) : undefined
  const unit = formatUnit(mainInfo?.unit)
  const mainName = mainVariable ? (MAIN_VARIABLE_NAMES[mainVariable] ?? mainInfo?.label ?? mainVariable) : '—'
  const mainPhrase = mainVariable ? (MAIN_VARIABLE_PHRASES[mainVariable] ?? mainName) : 'la variable principale'
  const threshold = cardNumber(info, 'threshold_p90')
  const tau = cardNumber(info, 'tau_probability')

  const latestQuery = useLatestPrediction(sensor?.id, model)
  const run = useRunPrediction(sensor?.id, model)
  const call = latestQuery.data
  const prediction = call?.prediction ?? null
  const forecast = forecastOf(prediction ?? undefined, mainVariable ?? '')

  const observations = useLatestObservations(sensorList).get(sensor?.id ?? '')
  const rows = useMemo(() => observations?.rows ?? [], [observations])
  const anchor = forecast.length ? forecast[0].time - forecast[0].horizon * HOUR : rows[0]?.time
  const series = useSeries(sensor?.id, mainVariable ?? '', anchor, rows)
  const measuredRow = rows.find((r) => r.time === anchor) ?? rows[0]

  const evaluationQuery = useEvaluation(analyst)
  const evaluation = evaluationQuery.data
  const { alerts } = useOpenAlerts()
  const earlyWarning = alerts.find((a) => a.sensorId === sensor?.id && a.type === 'EARLY_WARNING')

  const probability = prediction?.exceedanceProbability
  const risky = typeof probability === 'number' && tau !== undefined && probability >= tau
  const decimals = valueDecimals(threshold ?? forecast[0]?.value)

  const scores = useMemo(() => testScores(datasetModels), [datasetModels])
  const production = evaluation && mainVariable ? productionRows(evaluation, scores.models.map((s) => s.model), mainVariable) : undefined

  const others: OtherVariable[] = (sensor?.variableCodes ?? [])
    .filter((code) => code !== mainVariable)
    .map((code) => ({
      code,
      label: variables.get(code)?.label ?? code,
      unit: formatUnit(variables.get(code)?.unit),
      measured: measuredRow?.values[code],
      realError: realError(evaluation, model, code, 6),
    }))

  const modelOptions: SegmentedOption<ModelType>[] = (available.length ? available : MODEL_ORDER).map((type) => ({
    value: type,
    label: <ModelName type={type} inherit />,
  }))
  const paramCount = info?.card?.test_metrics && (info.card.test_metrics as Record<string, unknown>).param_count
  const modelNote = [
    MODELS[model].architecture,
    info ? `fenêtre ${info.windowSize} h` : null,
    typeof paramCount === 'number' ? `${formatNumber(paramCount, 0)} paramètres` : null,
  ]
    .filter(Boolean)
    .join(' · ')

  const scope = info ? (
    <>
      {mainName} (variable principale) à {horizonList(info.horizons)}, avec l’incertitude · prévu à partir de {info.variables.length}{' '}
      variables mesurées
    </>
  ) : (
    'Variable principale à +1 h, +6 h et +24 h, avec l’incertitude'
  )

  const select = (next: { capteur?: string; modele?: ModelType }) => {
    const query: Record<string, string> = {}
    const capteur = next.capteur ?? sensor?.code
    if (capteur) query.capteur = capteur
    query.modele = next.modele ?? model
    setParams(query, { replace: true })
  }

  const pageError = run.error ?? latestQuery.error ?? sensorsQuery.error ?? modelsQuery.error

  return (
    <div className="previsions">
      <PageHeader
        title="Prévisions"
        description={scope}
        actions={
          <>
            <label className="previsions__select">
              <span className="visually-hidden">Station</span>
              <select value={sensor?.code ?? ''} onChange={(event) => select({ capteur: event.target.value })}>
                {sensors.map((s) => (
                  <option key={s.code} value={s.code}>
                    {sensorOption(s)}
                  </option>
                ))}
              </select>
            </label>
            <TechSwitch />
          </>
        }
      />

      <div className="previsions__controls">
        <Segmented label="Modèle" options={modelOptions} value={model} onChange={(value) => select({ modele: value })} />
        <span className="previsions__model-note">{modelNote}</span>
        {analyst ? (
          <Button
            variant="primary"
            className="previsions__run"
            disabled={!sensor?.id || run.isPending}
            onClick={() => run.mutate()}
          >
            {run.isPending ? 'Calcul…' : 'Relancer la prévision'}
          </Button>
        ) : null}
      </div>

      {pageError ? <ErrorPanel error={pageError} technical={technical} /> : null}

      {risky ? (
        <SignalBanner
          kind="predicted"
          detail={`p = ${formatNumber(probability, 2)} ≥ seuil de décision ${formatNumber(tau, 2)}`}
          action={
            earlyWarning ? (
              <Link className="previsions__banner-link" to={`/alertes?id=${encodeURIComponent(earlyWarning.id)}`}>
                Voir l’alerte anticipée →
              </Link>
            ) : undefined
          }
        >
          Dépassement <strong>prévu</strong> dans 6 h
        </SignalBanner>
      ) : null}

      {prediction && anchor !== undefined ? (
        <>
          <ForecastChart
            mode="main"
            observed={series}
            forecast={forecast}
            now={anchor}
            unit={unit}
            decimals={decimals}
            caption={`${mainName} en ${unit} · 48 h mesurées, 24 h prévues`}
            threshold={
              threshold !== undefined
                ? {
                    value: threshold,
                    label: `seuil statistique P90 · ${formatNumber(threshold, decimals)} ${unit} (90 % des valeurs d’entraînement sont en dessous${
                      mainVariable && THRESHOLD_NOTES[mainVariable] ? ` ; ${THRESHOLD_NOTES[mainVariable]}` : ''
                    })`,
                  }
                : undefined
            }
          />
          <ForecastTiles forecast={forecast} unit={unit} decimals={decimals} threshold={threshold} probability={probability} tau={tau} />
          {technical && call ? (
            <dl className="previsions__tech" aria-label="Détails techniques">
              <div>
                <dt>HTTP</dt>
                <dd>{call.status}</dd>
              </div>
              <div>
                <dt>modèle</dt>
                <dd>{formatNumber(prediction.latencyMs, 1)} ms</dd>
              </div>
              <div>
                <dt>aller-retour</dt>
                <dd>{formatNumber(call.roundTripMs, 0)} ms</dd>
              </div>
              <div>
                <dt>prévision</dt>
                <dd>{prediction.id}</dd>
              </div>
              <div>
                <dt>publié sur</dt>
                <dd>{PREDICTION_TOPIC}</dd>
              </div>
            </dl>
          ) : null}
        </>
      ) : latestQuery.isPending ? (
        <p className="previsions__empty">Chargement de la dernière prévision…</p>
      ) : !pageError ? (
        <p className="previsions__empty">
          Aucune prévision {MODELS[model].label} pour cette station{analyst ? ' · lancez-en une avec « Relancer la prévision »' : ''}.
        </p>
      ) : null}

      <OtherVariables
        variables={others}
        prediction={prediction}
        measuredAt={measuredRow?.time}
        mainPhrase={mainPhrase}
        technical={technical}
      />

      <ComparisonPanel
        scores={scores}
        mainLabel={mainPhrase}
        unit={unit}
        production={production}
        productionAllowed={analyst}
        productionError={evaluationQuery.error?.message}
      />
    </div>
  )
}
