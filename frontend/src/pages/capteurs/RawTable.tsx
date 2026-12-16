import { useState } from 'react'
import type { MeasurementResponse } from '../../api/types'
import { DATA_TIME_ZONE } from '../../config/stationDisplay'
import { formatNumber, formatTime } from '../../lib/format'
import { Button, Panel, Table, type Column } from '../../ui'
import { valueDecimals } from './quality'
import './RawTable.css'

export const RAW_PAGE_SIZE = 50

const QUALITY_LABELS: Record<MeasurementResponse['quality'], string> = {
  VALID: 'valide',
  MISSING: 'manquante',
  OUT_OF_RANGE: 'hors plage',
}

const SOURCE_LABELS: Record<MeasurementResponse['source'], string> = {
  STREAM: 'flux du simulateur',
  CSV_IMPORT: 'import CSV',
}

const dayMonth = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'short', timeZone: DATA_TIME_ZONE })

interface RawTableProps {
  label: string
  code: string
  unit: string
  missingCode: number | undefined
  rows: MeasurementResponse[]
  technical: boolean
  loading: boolean
}

function lowerFirst(text: string): string {
  return /^.[a-zà-ÿ]/.test(text) ? text.charAt(0).toLowerCase() + text.slice(1) : text
}

export function RawTable({ label, code, unit, missingCode, rows, technical, loading }: RawTableProps) {
  const [page, setPage] = useState(0)
  const pages = Math.max(1, Math.ceil(rows.length / RAW_PAGE_SIZE))
  const current = Math.min(page, pages - 1)
  const visible = rows.slice(current * RAW_PAGE_SIZE, (current + 1) * RAW_PAGE_SIZE)
  const first = rows.length ? current * RAW_PAGE_SIZE + 1 : 0
  const last = current * RAW_PAGE_SIZE + visible.length

  const columns: Column<MeasurementResponse>[] = [
    {
      key: 'time',
      header: 'Heure',
      render: (r) => (
        <span className="raw-table__time">
          {dayMonth.format(Date.parse(r.time)).replace('.', '')} · {formatTime(r.time, DATA_TIME_ZONE)}
        </span>
      ),
    },
    {
      key: 'value',
      header: 'Valeur',
      numeric: true,
      render: (r) =>
        r.quality === 'VALID' && typeof r.value === 'number' ? (
          <span className="raw-table__value">
            {formatNumber(r.value, valueDecimals(r.value, unit))} {unit}
          </span>
        ) : (
          <span className="raw-table__none">—</span>
        ),
    },
    {
      key: 'quality',
      header: 'Qualité',
      render: (r) => (
        <span className={r.quality === 'VALID' ? 'raw-table__quality' : 'raw-table__quality raw-table__quality--flag'}>
          <i aria-hidden />
          {QUALITY_LABELS[r.quality]}
        </span>
      ),
    },
    {
      key: 'source',
      header: 'Source',
      render: (r) => <span className="raw-table__source">{technical ? r.source : SOURCE_LABELS[r.source]}</span>,
    },
  ]
  if (technical) {
    columns.push({
      key: 'raw',
      header: 'Code brut',
      render: (r) => {
        const raw = typeof r.value === 'number' ? r.value : r.quality === 'MISSING' ? missingCode : undefined
        return <code className="raw-table__raw">{`${code} = ${raw ?? 'null'}`}</code>
      },
    })
  }

  return (
    <Panel className="raw-table" aria-label="Mesures brutes">
      <div className="raw-table__head">
        <h2>Mesures brutes · {lowerFirst(label)}</h2>
        <div className="raw-table__pager">
          <span>
            {first} – {last} sur {rows.length} · page {current + 1} / {pages}
          </span>
          <Button aria-label="Page précédente" disabled={current === 0} onClick={() => setPage(current - 1)}>
            ‹
          </Button>
          <Button aria-label="Page suivante" disabled={current >= pages - 1} onClick={() => setPage(current + 1)}>
            ›
          </Button>
        </div>
      </div>
      <Table
        columns={columns}
        rows={visible}
        rowKey={(r) => `${r.time}-${r.source}`}
        empty={loading ? 'Chargement…' : 'Aucune mesure sur la période'}
        label={`Mesures brutes · ${label}`}
      />
    </Panel>
  )
}
