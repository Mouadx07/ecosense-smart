import { useCallback, useEffect, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router'
import { useAuth } from '../../auth/authContext'
import { PageHeader, Panel, Segmented, StatStrip, TechSwitch, useTechView, type StatCell } from '../../ui'
import { sensorOption } from '../carte/model'
import { HOUR, useSensors, useVariables } from '../carte/useCarteData'
import { AlertDetail } from './AlertDetail'
import { AlertList } from './AlertList'
import { STATUS_FILTERS, confirmedEarlyWarnings, mergeAlerts, raisedSince, statusFilterOf, type StatusFilter } from './alertText'
import { useAcknowledge, useAlertDetail, useAlertLists, useAlertRules } from './useAlertesData'
import './AlertesPage.css'

const CLOCK_MS = 60_000

function useNow(): number {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), CLOCK_MS)
    return () => clearInterval(timer)
  }, [])
  return now
}

export function AlertesPage() {
  const [params, setParams] = useSearchParams()
  const { hasRole } = useAuth()
  const analyst = hasRole('ANALYST')
  const { enabled: technical } = useTechView()
  const now = useNow()

  const lists = useAlertLists()
  const rulesQuery = useAlertRules(analyst)
  const sensorsQuery = useSensors()
  const variablesQuery = useVariables()

  const sensors = useMemo(() => [...(sensorsQuery.data ?? [])].sort((a, b) => a.code.localeCompare(b.code)), [sensorsQuery.data])
  const sensorCode = useCallback((id: string | undefined) => sensors.find((s) => s.id === id)?.code, [sensors])
  const unitOf = useCallback(
    (code: string | undefined) => variablesQuery.data?.find((v) => v.code === code)?.unit,
    [variablesQuery.data],
  )
  const ruleOf = useCallback((id: string | undefined) => rulesQuery.data?.find((r) => r.id === id), [rulesQuery.data])

  const status = statusFilterOf(params.get('statut'))
  const sensor = sensors.find((s) => s.code === params.get('capteur'))

  const update = (changes: Record<string, string | undefined>) =>
    setParams(
      (previous) => {
        const next = new URLSearchParams(previous)
        for (const [key, value] of Object.entries(changes)) {
          if (value) next.set(key, value)
          else next.delete(key)
        }
        return next
      },
      { replace: true },
    )

  const all = useMemo(
    () => mergeAlerts(lists.open, lists.acknowledged, lists.resolved),
    [lists.open, lists.acknowledged, lists.resolved],
  )
  const visible = useMemo(
    () => all.filter((a) => (status === 'ALL' || a.status === status) && (!sensor || a.sensorId === sensor.id)),
    [all, status, sensor],
  )

  const requestedId = params.get('id') ?? undefined
  const selectedId = requestedId ?? visible[0]?.id
  const detail = useAlertDetail(selectedId, all.find((a) => a.id === selectedId))
  const selected = detail.data
  const acknowledge = useAcknowledge()
  const acknowledgingSelected = acknowledge.variables !== undefined && acknowledge.variables === selected?.id

  const confirmed = confirmedEarlyWarnings(lists.resolved)
  const openCount = lists.open.length
  const cells: StatCell[] = [
    { label: 'À traiter', value: openCount, signal: openCount > 0 },
    { label: 'Acquittées', value: lists.acknowledged.length },
    { label: 'Résolues', value: lists.resolved.length },
    { label: 'Levées · 24 h', value: raisedSince(all, now - 24 * HOUR) },
    {
      label: 'Anticipations confirmées',
      value: (
        <>
          {confirmed.confirmed}
          <span className="alertes__ratio">
            {' '}
            / {confirmed.total} · {confirmed.text}
          </span>
        </>
      ),
    },
  ]

  const filter = STATUS_FILTERS.find((f) => f.value === status) ?? STATUS_FILTERS[0]

  return (
    <div className="alertes">
      <PageHeader
        title="Alertes"
        description="Seuils, anomalies, dépassements anticipés et dérive des modèles"
        actions={<TechSwitch />}
      />
      <StatStrip cells={cells} label="Synthèse des alertes" />

      <div className="alertes__body">
        <Panel className="alertes__list" role="region" aria-label="Liste des alertes">
          <div className="alertes__filters">
            <Segmented<StatusFilter>
              label="Statut"
              options={STATUS_FILTERS.map((f) => ({ value: f.value, label: f.label }))}
              value={status}
              onChange={(value) => update({ statut: STATUS_FILTERS.find((f) => f.value === value)?.param, id: undefined })}
            />
            <label className="alertes__select">
              <span className="visually-hidden">Station</span>
              <select value={sensor?.code ?? ''} onChange={(event) => update({ capteur: event.target.value || undefined, id: undefined })}>
                <option value="">Toutes les stations</option>
                {sensors.map((s) => (
                  <option key={s.id} value={s.code}>
                    {sensorOption(s)}
                  </option>
                ))}
              </select>
            </label>
            <span className={lists.connected ? 'alertes__live' : 'alertes__live is-offline'} role="status">
              <span className="alertes__live-dot" aria-hidden />
              {lists.connected ? 'Mise à jour en direct' : 'Hors ligne'}
            </span>
          </div>
          {lists.error ? (
            <p className="alertes__message" role="alert">
              {lists.error.message}
            </p>
          ) : lists.isLoading ? (
            <p className="alertes__message">Chargement…</p>
          ) : (
            <AlertList
              alerts={visible}
              selectedId={selectedId}
              onSelect={(id) => update({ id })}
              sensorCode={sensorCode}
              unitOf={unitOf}
              ruleOf={ruleOf}
              empty={filter.empty}
              now={now}
            />
          )}
        </Panel>

        <div className="alertes__detail">
          {selected ? (
            <AlertDetail
              key={selected.id}
              alert={selected}
              sensorCode={sensorCode(selected.sensorId)}
              unit={unitOf(selected.variableCode)}
              rule={ruleOf(selected.ruleId)}
              canAcknowledge={analyst}
              technical={technical}
              onAcknowledge={() => acknowledge.mutate(selected.id)}
              acknowledging={acknowledgingSelected && acknowledge.isPending}
              acknowledgeError={acknowledgingSelected ? acknowledge.error?.message : undefined}
            />
          ) : (
            <Panel className="alertes__placeholder">
              {detail.error ? detail.error.message : selectedId ? 'Chargement…' : 'Sélectionnez une alerte pour voir son détail'}
            </Panel>
          )}
        </div>
      </div>
    </div>
  )
}
