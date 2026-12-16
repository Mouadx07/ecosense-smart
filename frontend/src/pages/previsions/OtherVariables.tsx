import type { PredictionResponse } from '../../api/types'
import { DATA_TIME_ZONE } from '../../config/stationDisplay'
import { formatMeasured, formatNumber, formatTime } from '../../lib/format'
import { Table, type Column } from '../../ui'
import { valueDecimals } from '../carte/model'

export interface OtherVariable {
  code: string
  label: string
  unit: string
  measured: number | null | undefined
  /** MAE at +6 h on real observations, technical view only. */
  realError?: number | null
}

interface OtherVariablesProps {
  variables: OtherVariable[]
  prediction: PredictionResponse | null | undefined
  measuredAt: number | undefined
  mainPhrase: string
  technical: boolean
}

function valueAt(prediction: PredictionResponse | null | undefined, code: string, horizon: number): number | undefined {
  return prediction?.values.find((v) => v.variableCode === code && v.horizonHours === horizon)?.value
}

export function OtherVariables({ variables, prediction, measuredAt, mainPhrase, technical }: OtherVariablesProps) {
  const forecastCell = (horizon: number) => (row: OtherVariable) => {
    const value = valueAt(prediction, row.code, horizon)
    return <span className="previsions__secondary-value">{formatNumber(value, valueDecimals(value ?? row.measured))}</span>
  }

  const columns: Column<OtherVariable>[] = [
    {
      key: 'variable',
      header: 'Variable',
      width: '32%',
      render: (row) => (
        <>
          {row.label}
          {row.unit ? <span className="previsions__unit">{row.unit}</span> : null}
        </>
      ),
    },
    {
      key: 'measured',
      header: measuredAt !== undefined ? `Mesuré à ${formatTime(measuredAt, DATA_TIME_ZONE)}` : 'Mesuré',
      numeric: true,
      render: (row) =>
        typeof row.measured === 'number' ? (
          formatMeasured(row.measured, valueDecimals(row.measured))
        ) : (
          <span className="previsions__missing">manquant</span>
        ),
    },
    { key: 'h1', header: '+1 h', numeric: true, render: forecastCell(1) },
    { key: 'h6', header: '+6 h', numeric: true, render: forecastCell(6) },
    { key: 'h24', header: '+24 h', numeric: true, render: forecastCell(24) },
  ]
  if (technical) {
    columns.push({
      key: 'error',
      header: 'erreur réelle +6 h',
      numeric: true,
      render: (row) => <span className="previsions__secondary-value">{formatNumber(row.realError, valueDecimals(row.realError))}</span>,
    })
  }

  return (
    <section className="previsions__section" aria-label="Autres variables prévues">
      <div className="previsions__section-head">
        <h2>Autres variables prévues</h2>
        <span>Prévision secondaire · sans intervalle ni seuil · le modèle est optimisé pour {mainPhrase}</span>
      </div>
      <Table
        label="Autres variables prévues"
        columns={columns}
        rows={variables}
        rowKey={(row) => row.code}
        empty="Aucune autre variable prévue"
      />
    </section>
  )
}
