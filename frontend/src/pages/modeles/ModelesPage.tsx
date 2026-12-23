import { useMemo } from 'react'
import { useSearchParams } from 'react-router'
import type { VariableDto } from '../../api/types'
import { useAuth } from '../../auth/authContext'
import { DATASET_PHRASES } from '../../config/stationDisplay'
import { formatNumber, formatPercent } from '../../lib/format'
import { modelTypeLabel } from '../../lib/labels'
import { PageHeader, Panel, Segmented, StatStrip, type SegmentedOption, type StatCell } from '../../ui'
import { confirmedEarlyWarnings } from '../alertes/alertText'
import { useAlertLists, useAlertRules } from '../alertes/useAlertesData'
import { useModels, useSensors, useVariables } from '../carte/useCarteData'
import { realError } from '../previsions/comparison'
import { useEvaluation } from '../previsions/usePrevisionsData'
import { DATASETS, DATASET_TOGGLE_LABELS, datasetView, type DatasetKey } from './datasetView'
import { Evidence } from './Evidence'
import { coverageOf, latestDrift, relativeGap, trainedAt, verdict } from './modelCard'
import { ModelStrip } from './ModelStrip'
import { TechSheet } from './TechSheet'
import { useLatencies } from './useModelesData'
import { VariableErrors } from './VariableErrors'
import { VerdictPanel } from './VerdictPanel'
import './ModelesPage.css'

function isDataset(value: string | null): value is DatasetKey {
  return (DATASETS as readonly string[]).includes(value ?? '')
}

export function ModelesPage() {
  const [params, setParams] = useSearchParams()
  const requested = params.get('jeu')
  const dataset: DatasetKey = isDataset(requested) ? requested : 'UCI_AIR_QUALITY'
  const { hasRole } = useAuth()
  const analyst = hasRole('ANALYST')

  const modelsQuery = useModels()
  const sensorsQuery = useSensors()
  const variablesQuery = useVariables()

  const views = useMemo(() => {
    const variables = new Map<string, VariableDto>()
    for (const v of variablesQuery.data ?? []) variables.set(v.code, v)
    return DATASETS.map((d) => datasetView(d, modelsQuery.data ?? [], sensorsQuery.data ?? [], variables))
  }, [modelsQuery.data, sensorsQuery.data, variablesQuery.data])
  const view = views.find((v) => v.dataset === dataset) ?? views[0]

  const sensorIds = useMemo(() => view.sensors.flatMap((s) => (s.id ? [s.id] : [])), [view.sensors])
  const latencies = useLatencies(sensorIds, view.types)
  const evaluationQuery = useEvaluation(analyst)
  const evaluation = evaluationQuery.data
  const alertLists = useAlertLists()
  const rules = useAlertRules(analyst).data ?? []

  const anyModel = view.models.TRANSFORMER ?? view.models.GRU ?? (modelsQuery.data ?? [])[0]
  const trained = trainedAt(anyModel)
  const description = [
    'GRU et Transformer comparés sur la même tâche',
    anyModel ? `version ${anyModel.version}` : null,
    trained ? `entraînés le ${trained}` : null,
  ]
    .filter(Boolean)
    .join(' · ')

  const scoreOf = (type: 'GRU' | 'TRANSFORMER') => view.scores.models.find((s) => s.model === type)
  const verdictValue = verdict(
    view.models.GRU,
    view.models.TRANSFORMER,
    scoreOf('GRU')?.mae ?? { 1: null, 6: null, 24: null },
    scoreOf('TRANSFORMER')?.mae ?? { 1: null, 6: null, 24: null },
  )

  const sensorSet = new Set(sensorIds)
  const mainCode = view.main?.code
  const coverage = evaluation ? coverageOf(evaluation, mainCode) : null
  const liveModel = view.scores.best[6] ?? 'TRANSFORMER'
  const live = mainCode ? realError(evaluation, liveModel, mainCode, 6) : null
  const tested = view.scores.models.find((s) => s.model === liveModel)?.mae[6] ?? null
  const gap = relativeGap(live, tested)

  const allAlerts = [...alertLists.open, ...alertLists.acknowledged, ...alertLists.resolved]
  const drift = latestDrift(allAlerts, sensorSet)
  const driftRule = rules.find((r) => r.id === drift?.ruleId) ?? rules.find((r) => r.type === 'MODEL_DRIFT' && r.enabled)
  const driftLimit = typeof driftRule?.driftRatio === 'number' ? driftRule.driftRatio : null
  const driftWindow = typeof driftRule?.driftWindowHours === 'number' ? driftRule.driftWindowHours : null
  const driftRatio = typeof drift?.driftRatio === 'number' ? drift.driftRatio : null
  const confirmed = confirmedEarlyWarnings(alertLists.resolved.filter((a) => sensorSet.has(a.sensorId)))

  const restricted = 'réservé aux analystes'
  const production: StatCell[] = [
    {
      label: 'Valeurs dans l’intervalle 90 %',
      value: coverage ? formatPercent(coverage.ratio, 1) : '—',
      caption: !analyst ? restricted : coverage?.count ? `${formatNumber(coverage.count, 0)} prévisions vérifiées` : 'aucune prévision vérifiée',
    },
    {
      label: `Erreur réelle à +6 h · ${modelTypeLabel(liveModel)}`,
      value: formatNumber(live, 2),
      unit: live !== null && tested !== null ? `vs ${formatNumber(tested, 2)} en test` : undefined,
      caption: !analyst ? restricted : gap !== null ? `écart ${gap >= 0 ? '+' : '−'}${formatPercent(Math.abs(gap))}` : 'moins de 10 prévisions vérifiées',
    },
    {
      label: drift ? `Dérive du ${modelTypeLabel(drift.modelType)}${driftWindow ? ` (${driftWindow} h)` : ''}` : 'Dérive des modèles',
      value: driftRatio !== null ? `×${formatNumber(driftRatio, 1)}` : '—',
      signal: driftRatio !== null && driftLimit !== null && driftRatio > driftLimit,
      caption: driftLimit !== null ? `alerte au-delà de ×${formatNumber(driftLimit, 1)}` : drift ? 'dernière alerte de dérive' : 'aucune dérive signalée',
    },
    {
      label: 'Anticipations confirmées',
      value: confirmed.total ? String(confirmed.confirmed) : '—',
      unit: confirmed.total ? `/ ${confirmed.total}` : undefined,
      caption: confirmed.total ? `précision ${confirmed.text}` : 'aucune alerte anticipée clôturée',
    },
  ]

  const datasetOptions: SegmentedOption<DatasetKey>[] = DATASETS.map((d) => ({ value: d, label: DATASET_TOGGLE_LABELS[d] }))
  const error = modelsQuery.error ?? sensorsQuery.error

  return (
    <div className="modeles">
      <PageHeader
        title="Modèles"
        description={description}
        actions={<Segmented label="Jeu de données" options={datasetOptions} value={dataset} onChange={(value) => setParams({ jeu: value }, { replace: true })} />}
      />

      {error ? (
        <Panel className="modeles__error" role="alert">
          {error.message}
        </Panel>
      ) : null}

      {modelsQuery.isPending ? (
        <p className="modeles__empty">Chargement des fiches modèles…</p>
      ) : view.types.length === 0 ? (
        <p className="modeles__empty">Aucun modèle chargé pour ce jeu de données.</p>
      ) : (
        <>
          <VerdictPanel
            verdict={verdictValue}
            references={view.scores.references}
            mainName={view.mainName}
            unit={view.unit}
            caption={view.scores.caption}
          />
          <ModelStrip scores={view.scores} models={view.models} mainName={view.mainName} unit={view.unit} />
          <TechSheet
            datasetPhrase={DATASET_PHRASES[dataset]}
            types={view.types}
            models={view.models}
            scores={view.scores}
            latencies={latencies}
            unit={view.unit}
            decimals={view.decimals}
          />
          <VariableErrors views={views} selected={view} evaluation={evaluation} evaluationAllowed={analyst} />
        </>
      )}

      <section className="modeles__production" aria-labelledby="production-title">
        <div className="modeles__section-head">
          <h2 id="production-title">En production</h2>
          <span>depuis le démarrage du rejeu · {view.mainName}</span>
        </div>
        <StatStrip cells={production} label="En production" />
      </section>

      {dataset === 'UCI_AIR_QUALITY' ? <Evidence /> : null}
    </div>
  )
}
