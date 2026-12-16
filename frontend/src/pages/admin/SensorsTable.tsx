import { useState } from 'react'
import type { SensorDto } from '../../api/types'
import { Button, Table, type Column } from '../../ui'
import { useSaveSensor } from './useAdminData'

type SensorStatus = SensorDto['status']

const STATUS_LABELS: Record<SensorStatus, string> = {
  ACTIVE: 'En service',
  INACTIVE: 'Hors service',
  MAINTENANCE: 'Maintenance',
}

interface Draft {
  name: string
  stationId: string
  status: SensorStatus
}

export function SensorsTable({ sensors, technical }: { sensors: SensorDto[]; technical: boolean }) {
  const save = useSaveSensor()
  const [editingId, setEditingId] = useState<string>()
  const [draft, setDraft] = useState<Draft>({ name: '', stationId: '', status: 'ACTIVE' })
  const [error, setError] = useState<string>()

  const start = (sensor: SensorDto) => {
    setEditingId(sensor.id)
    setDraft({ name: sensor.name, stationId: sensor.stationId, status: sensor.status })
    setError(undefined)
    save.reset()
  }

  const submit = (sensor: SensorDto) => {
    if (!draft.name.trim()) return setError('Le nom est obligatoire')
    if (!draft.stationId.trim()) return setError('La station est obligatoire')
    save.mutate(
      { ...sensor, name: draft.name.trim(), stationId: draft.stationId.trim(), status: draft.status },
      { onSuccess: () => setEditingId(undefined) },
    )
  }

  const editing = (sensor: SensorDto) => sensor.id === editingId

  const columns: Column<SensorDto>[] = [
    {
      key: 'code',
      header: 'Code',
      render: (s) => (
        <span className="admin__code">
          {s.code}
          {technical ? <span className="admin__id">{s.id}</span> : null}
        </span>
      ),
    },
    {
      key: 'name',
      header: 'Nom',
      render: (s) =>
        editing(s) ? (
          <input
            className="input input--compact"
            aria-label={`Nom de ${s.code}`}
            value={draft.name}
            onChange={(e) => setDraft({ ...draft, name: e.target.value })}
          />
        ) : (
          s.name
        ),
    },
    {
      key: 'station',
      header: 'Station',
      render: (s) =>
        editing(s) ? (
          <input
            className="input input--compact"
            aria-label={`Station de ${s.code}`}
            value={draft.stationId}
            onChange={(e) => setDraft({ ...draft, stationId: e.target.value })}
          />
        ) : (
          s.stationId
        ),
    },
    {
      key: 'status',
      header: 'État',
      render: (s) =>
        editing(s) ? (
          <select
            className="input input--compact"
            aria-label={`État de ${s.code}`}
            value={draft.status}
            onChange={(e) => setDraft({ ...draft, status: e.target.value as SensorStatus })}
          >
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
        ) : (
          STATUS_LABELS[s.status] ?? s.status
        ),
    },
    { key: 'variables', header: 'Variables', render: (s) => <span className="admin__codes">{s.variableCodes.join(' · ')}</span> },
    {
      key: 'actions',
      header: <span className="visually-hidden">Actions</span>,
      width: '200px',
      render: (s) =>
        editing(s) ? (
          <span className="admin__actions">
            <Button onClick={() => submit(s)} disabled={save.isPending}>
              {save.isPending ? 'Enregistrement…' : 'Enregistrer'}
            </Button>
            <Button onClick={() => setEditingId(undefined)}>Annuler</Button>
          </span>
        ) : (
          <span className="admin__actions">
            <Button onClick={() => start(s)} disabled={editingId !== undefined}>
              Modifier
            </Button>
          </span>
        ),
    },
  ]

  const message = error ?? save.error?.message
  return (
    <section className="admin__section" aria-labelledby="admin-sensors">
      <h2 id="admin-sensors">Capteurs</h2>
      <Table label="Capteurs" columns={columns} rows={sensors} rowKey={(s) => s.id ?? s.code} selectedKey={editingId} />
      {message && editingId ? (
        <p className="admin__error" role="alert">
          {message}
        </p>
      ) : null}
    </section>
  )
}
