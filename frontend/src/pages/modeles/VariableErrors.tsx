import { useState } from 'react'
import type { EvaluationResponse, ModelType } from '../../api/types'
import { MODEL_ORDER } from '../../config/models'
import { DATASET_PHRASES } from '../../config/stationDisplay'
import { ModelName, Segmented, Table, VariableChip, type Column, type SegmentedOption } from '../../ui'
import { HORIZONS, formatScore, realError, type ByHorizon } from '../previsions/comparison'
import type { DatasetView, ModelVariable } from './datasetView'
import { EMPTY_BY_HORIZON, formatError, variableErrors } from './modelCard'
import './VariableErrors.css'

interface VariableErrorsProps {
  views: DatasetView[]
  selected: DatasetView
  evaluation: EvaluationResponse[] | undefined
  evaluationAllowed: boolean
}

interface MainRow {
  key: string
  label: string
  mae: ByHorizon
  rmse: ByHorizon
}

interface VariableRow {
  variable: ModelVariable
  mae: ByHorizon
  real: number | null
}

const PENDING_NOTE = 'à calculer (export du notebook)'

export function VariableErrors({ views, selected, evaluation, evaluationAllowed }: VariableErrorsProps) {
  const [model, setModel] = useState<ModelType>('TRANSFORMER')

  const mainRows: MainRow[] = views.map((view) => {
    const score = view.scores.models.find((s) => s.model === model)
    const station = view.sensor?.code
    return {
      key: view.dataset,
      label: `${view.main?.code ?? view.main?.name ?? '—'}${station ? ` (${station})` : ''}`,
      mae: score?.mae ?? EMPTY_BY_HORIZON,
      rmse: score?.rmse ?? EMPTY_BY_HORIZON,
    }
  })

  const testMae = variableErrors(selected.models[model], 'test_mae_by_variable')
  const variableRows: VariableRow[] = selected.variables.map((variable) => ({
    variable,
    mae: testMae?.[variable.name] ?? EMPTY_BY_HORIZON,
    real: variable.code ? realError(evaluation, model, variable.code, 6) : null,
  }))

  const mainColumns: Column<MainRow>[] = [
    { key: 'variable', header: 'Variable', render: (row) => <span className="variable-errors__main">{row.label}</span> },
    ...HORIZONS.map((h): Column<MainRow> => ({ key: `mae-${h}`, header: `MAE +${h} h`, numeric: true, render: (row) => formatScore(row.mae[h]) })),
    ...HORIZONS.map((h): Column<MainRow> => ({ key: `rmse-${h}`, header: `RMSE +${h} h`, numeric: true, render: (row) => formatScore(row.rmse[h]) })),
  ]

  const variableColumns: Column<VariableRow>[] = [
    {
      key: 'variable',
      header: 'Variable',
      render: (row) => (
        <span className="variable-errors__name">
          {row.variable.label}
          {row.variable.unit ? <span className="variable-errors__unit">{row.variable.unit}</span> : null}
          {row.variable.main ? <VariableChip /> : <span className="variable-errors__role">secondaire</span>}
        </span>
      ),
    },
    ...HORIZONS.map((h): Column<VariableRow> => ({ key: `mae-${h}`, header: `MAE +${h} h`, numeric: true, render: (row) => formatError(row.mae[h]) })),
    {
      key: 'real',
      header: 'réel +6 h',
      numeric: true,
      render: (row) => formatError(row.real),
    },
  ]

  const options: SegmentedOption<ModelType>[] = MODEL_ORDER.map((type) => ({ value: type, label: <ModelName type={type} inherit /> }))
  const scoreCaption = views.find((v) => v.dataset === selected.dataset)?.scores.caption

  return (
    <section className="variable-errors" aria-labelledby="variable-errors-title">
      <div className="variable-errors__head">
        <h2 id="variable-errors-title">Erreur par variable et par horizon</h2>
        <span className="variable-errors__sub">jeu de test, unités réelles</span>
        <Segmented label="Modèle du tableau" options={options} value={model} onChange={(value) => setModel(value)} />
      </div>
      <div className="variable-errors__tables">
        <div className="variable-errors__block">
          <h3>
            Variables principales <span>{scoreCaption}</span>
          </h3>
          <Table columns={mainColumns} rows={mainRows} rowKey={(row) => row.key} label="Variables principales" />
        </div>
        <div className="variable-errors__block">
          <h3>
            Toutes les variables · {DATASET_PHRASES[selected.dataset]} <span>modèle servi</span>
          </h3>
          <Table
            columns={variableColumns}
            rows={variableRows}
            rowKey={(row) => row.variable.name}
            label={`Toutes les variables · ${DATASET_PHRASES[selected.dataset]}`}
          />
          <p className="variable-errors__note">
            {testMae ? null : <>Colonnes MAE : {PENDING_NOTE}. </>}
            {evaluationAllowed
              ? '« réel +6 h » : erreur sur les mesures rejouées, affichée à partir de 10 prévisions vérifiées.'
              : '« réel +6 h » : réservé aux analystes.'}
          </p>
        </div>
      </div>
    </section>
  )
}
