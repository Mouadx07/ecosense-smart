import { MODELS } from '../../config/models'
import { formatPercent } from '../../lib/format'
import { DotPlot, ModelName, Table, type Column, type DotPlotRow } from '../../ui'
import {
  dotPlotScale,
  formatScore,
  HORIZONS,
  MIN_EVALUATION_COUNT,
  type Horizon,
  type ModelScores,
  type ProductionRow,
  type ReferenceScores,
  type TestScores,
} from './comparison'
import './ComparisonPanel.css'

interface ComparisonPanelProps {
  scores: TestScores
  mainLabel: string
  unit: string
  production: ProductionRow[] | undefined
  /** Production errors need the ANALYST role. */
  productionAllowed: boolean
  productionError: string | undefined
}

type ScoreRow = { kind: 'model'; scores: ModelScores } | { kind: 'reference'; reference: ReferenceScores }

export function ComparisonPanel({ scores, mainLabel, unit, production, productionAllowed, productionError }: ComparisonPanelProps) {
  const { domain, ticks } = dotPlotScale(scores)
  const plotRows: DotPlotRow[] = HORIZONS.map((h) => ({
    label: `+${h} h`,
    values: scores.models.map((s) => ({ model: s.model, value: s.mae[h] })),
    references: scores.references.flatMap((r) => (r.mae[h] === null ? [] : [r.mae[h] as number])),
  }))

  const scoreCell = (h: Horizon, metric: 'mae' | 'rmse') => (row: ScoreRow) => {
    if (row.kind === 'reference') {
      return <span className="comparison__reference">{metric === 'mae' ? formatScore(row.reference.mae[h]) : '—'}</span>
    }
    const best = metric === 'mae' && scores.best[h] === row.scores.model
    return <span className={best ? 'comparison__best' : 'comparison__value'}>{formatScore(row.scores[metric][h])}</span>
  }

  const columns: Column<ScoreRow>[] = [
    {
      key: 'model',
      header: 'Modèle',
      render: (row) =>
        row.kind === 'model' ? <ModelName type={row.scores.model} /> : <span className="comparison__reference">{row.reference.label}</span>,
    },
    {
      key: 'window',
      header: 'Fenêtre',
      numeric: true,
      render: (row) => (row.kind === 'model' ? `${row.scores.windowSize} h` : ''),
    },
    ...HORIZONS.map((h) => ({ key: `mae-${h}`, header: `MAE +${h} h`, numeric: true, render: scoreCell(h, 'mae') })),
    ...HORIZONS.map((h) => ({ key: `rmse-${h}`, header: `RMSE +${h} h`, numeric: true, render: scoreCell(h, 'rmse') })),
  ]
  const rows: ScoreRow[] = [
    ...scores.models.map((s): ScoreRow => ({ kind: 'model', scores: s })),
    ...scores.references.map((r): ScoreRow => ({ kind: 'reference', reference: r })),
  ]

  const productionCell = (h: Horizon, metric: 'mae' | 'rmse' | 'coverage') => (row: ProductionRow) =>
    metric === 'coverage' ? formatPercent(row.coverage[h]) : formatScore(row[metric][h])
  const productionColumns: Column<ProductionRow>[] = [
    { key: 'model', header: 'Modèle', render: (row) => <ModelName type={row.model} /> },
    ...HORIZONS.map((h) => ({ key: `mae-${h}`, header: `MAE +${h} h`, numeric: true, render: productionCell(h, 'mae') })),
    ...HORIZONS.map((h) => ({ key: `rmse-${h}`, header: `RMSE +${h} h`, numeric: true, render: productionCell(h, 'rmse') })),
    ...HORIZONS.map((h) => ({ key: `cov-${h}`, header: `Couverture +${h} h`, numeric: true, render: productionCell(h, 'coverage') })),
  ]

  const servedLine =
    scores.source === 'seed_mean'
      ? scores.models.map((s) => `${MODELS[s.model].label} ${formatScore(s.servedMae[6])}`).join(' · ')
      : undefined

  return (
    <section className="comparison" aria-label="Comparaison sur le jeu de test">
      <div className="previsions__section-head">
        <h2>Comparaison sur le jeu de test</h2>
        <span>
          Erreur absolue moyenne sur {mainLabel}
          {unit ? ` (${unit})` : ''} · {scores.caption} · plus à gauche = meilleur
        </span>
      </div>
      <div className="comparison__body">
        <div className="comparison__plot">
          <DotPlot rows={plotRows} domain={domain} ticks={ticks} />
          {scores.references.length ? (
            <p className="comparison__note">Traits fins : {scores.references.map((r) => r.label.toLowerCase()).join(', ')}</p>
          ) : null}
        </div>
        <div className="comparison__table">
          <Table label="Erreurs sur le jeu de test" columns={columns} rows={rows} rowKey={(row) => (row.kind === 'model' ? row.scores.model : row.reference.key)} />
          <p className="comparison__note">
            En blanc : le meilleur entre GRU et Transformer à chaque horizon (MAE). Multitâche : extension, hors classement.
            {servedLine ? <span className="comparison__served">Modèle servi, MAE +6 h : {servedLine}</span> : null}
          </p>
        </div>
      </div>

      <div className="comparison__production">
        <div className="previsions__section-head">
          <h3>En production</h3>
          <span>Erreurs mesurées sur les vraies observations · « — » tant que moins de {MIN_EVALUATION_COUNT} prévisions sont évaluées</span>
        </div>
        {!productionAllowed ? (
          <p className="comparison__note">Réservé aux analystes.</p>
        ) : productionError ? (
          <p className="comparison__note">{productionError}</p>
        ) : (
          <Table
            label="Erreurs en production"
            columns={productionColumns}
            rows={production ?? []}
            rowKey={(row) => row.model}
            empty="Chargement…"
          />
        )}
      </div>
    </section>
  )
}

