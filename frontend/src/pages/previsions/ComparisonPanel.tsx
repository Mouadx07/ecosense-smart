import { Link } from 'react-router'
import { formatPercent } from '../../lib/format'
import { ModelName, Table, type Column } from '../../ui'
import { formatScore, HORIZONS, MIN_EVALUATION_COUNT, type Horizon, type ProductionRow } from './comparison'
import './ComparisonPanel.css'

interface ComparisonPanelProps {
  dataset: string | undefined
  production: ProductionRow[] | undefined
  /** Production errors need the ANALYST role. */
  productionAllowed: boolean
  productionError: string | undefined
}

export function ComparisonPanel({ dataset, production, productionAllowed, productionError }: ComparisonPanelProps) {
  const productionCell = (h: Horizon, metric: 'mae' | 'rmse' | 'coverage') => (row: ProductionRow) =>
    metric === 'coverage' ? formatPercent(row.coverage[h]) : formatScore(row[metric][h])
  const productionColumns: Column<ProductionRow>[] = [
    { key: 'model', header: 'Modèle', render: (row) => <ModelName type={row.model} /> },
    ...HORIZONS.map((h) => ({ key: `mae-${h}`, header: `MAE +${h} h`, numeric: true, render: productionCell(h, 'mae') })),
    ...HORIZONS.map((h) => ({ key: `rmse-${h}`, header: `RMSE +${h} h`, numeric: true, render: productionCell(h, 'rmse') })),
    ...HORIZONS.map((h) => ({ key: `cov-${h}`, header: `Couverture +${h} h`, numeric: true, render: productionCell(h, 'coverage') })),
  ]

  return (
    <section className="comparison" aria-labelledby="comparison-title">
      <div className="previsions__section-head">
        <h2 id="comparison-title">En production</h2>
        <span>Erreurs mesurées sur les vraies observations · « — » tant que moins de {MIN_EVALUATION_COUNT} prévisions sont évaluées</span>
        {dataset ? (
          <Link className="comparison__link" to={`/modeles?jeu=${encodeURIComponent(dataset)}`}>
            Comparer les modèles →
          </Link>
        ) : null}
      </div>
      {!productionAllowed ? (
        <p className="comparison__note">Réservé aux analystes.</p>
      ) : productionError ? (
        <p className="comparison__note">{productionError}</p>
      ) : (
        <Table label="Erreurs en production" columns={productionColumns} rows={production ?? []} rowKey={(row) => row.model} empty="Chargement…" />
      )}
    </section>
  )
}
