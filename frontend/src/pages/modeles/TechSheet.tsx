import type { ReactNode } from 'react'
import type { ModelInfo, ModelType } from '../../api/types'
import { MODELS } from '../../config/models'
import { formatNumber } from '../../lib/format'
import { Table, type Column } from '../../ui'
import { cardNumber } from '../carte/model'
import { HORIZONS, formatScore, type ByHorizon, type TestScores } from '../previsions/comparison'
import { cardHorizonValue, metricNumber, offlineLatency, type LatencySummary } from './modelCard'
import './TechSheet.css'

interface TechSheetProps {
  datasetPhrase: string
  types: ModelType[]
  models: Partial<Record<ModelType, ModelInfo>>
  scores: TestScores
  latencies: Map<ModelType, LatencySummary>
  unit: string
  decimals: number
}

interface SheetRow {
  key: string
  label: ReactNode
  value: (type: ModelType) => ReactNode
}

function triple(values: ByHorizon | undefined): string {
  return values ? HORIZONS.map((h) => formatScore(values[h])).join(' · ') : '—'
}

function Latency({ live, model }: { live: LatencySummary | undefined; model: ModelInfo | undefined }) {
  const offline = offlineLatency(model)
  return (
    <span className="tech-sheet__stack">
      <span>{live && live.median !== null ? `${formatNumber(live.median, 1)} ms (médiane, n = ${live.count})` : '—'}</span>
      {offline && offline.single !== null ? (
        <span className="tech-sheet__caption">
          hors ligne : {formatNumber(offline.single, 2)} ms pour 1 exemple
          {offline.batchPerExample !== null ? `, ${formatNumber(offline.batchPerExample, 3)} ms par exemple en lot` : ''}
        </span>
      ) : null}
    </span>
  )
}

export function TechSheet({ datasetPhrase, types, models, scores, latencies, unit, decimals }: TechSheetProps) {
  const scoreOf = (type: ModelType) => scores.models.find((s) => s.model === type)
  const rows: SheetRow[] = [
    { key: 'window', label: 'Historique lu en entrée', value: (t) => (models[t] ? `${models[t].windowSize} h` : '—') },
    { key: 'params', label: 'Paramètres', value: (t) => formatNumber(metricNumber(models[t], 'param_count'), 0) },
    { key: 'seed', label: 'Graine du modèle servi', value: (t) => formatNumber(metricNumber(models[t], 'selected_seed'), 0) },
    { key: 'mae', label: 'MAE test +1 / +6 / +24 h', value: (t) => triple(scoreOf(t)?.mae) },
    { key: 'rmse', label: 'RMSE test +1 / +6 / +24 h', value: (t) => triple(scoreOf(t)?.rmse) },
    { key: 'latency', label: "Latence d'inférence", value: (t) => <Latency live={latencies.get(t)} model={models[t]} /> },
    {
      key: 'threshold',
      label: "Seuil d'alerte",
      value: (t) => {
        const value = cardNumber(models[t], 'threshold_p90')
        return value !== undefined ? `${formatNumber(value, decimals)} ${unit}` : '—'
      },
    },
    {
      key: 'interval',
      label: 'Intervalle 90 % à +6 h',
      value: (t) => {
        const q = cardHorizonValue(models[t], 'conformal_q', 6)
        return q !== null ? `± ${formatNumber(q, decimals)}` : '—'
      },
    },
    { key: 'tau', label: 'Seuil de décision (probabilité)', value: (t) => formatNumber(cardNumber(models[t], 'tau_probability'), 2) },
  ]

  const columns: Column<SheetRow>[] = [
    { key: 'label', header: `Fiche technique · ${datasetPhrase}`, width: '31%', render: (row) => <span className="tech-sheet__label">{row.label}</span> },
    ...types.map(
      (type): Column<SheetRow> => ({
        key: type,
        header: <span className="tech-sheet__model">{MODELS[type].label}</span>,
        render: (row) => <span className="tech-sheet__value">{row.value(type)}</span>,
      }),
    ),
  ]

  return (
    <div className="tech-sheet">
      <Table columns={columns} rows={rows} rowKey={(row) => row.key} label="Fiche technique" />
      <p className="tech-sheet__note">MAE et RMSE : {scores.caption}</p>
    </div>
  )
}
