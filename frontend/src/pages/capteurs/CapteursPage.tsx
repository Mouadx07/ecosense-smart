import { useMemo, useState } from 'react'
import { useSearchParams } from 'react-router'
import type { SensorDto, VariableDto } from '../../api/types'
import { DATA_TIME_ZONE } from '../../config/stationDisplay'
import { formatDate, formatNumber, formatPercent, formatTime } from '../../lib/format'
import { PageHeader, Panel, Segmented, StatStrip, TechSwitch, useTechView, type SegmentedOption, type StatCell } from '../../ui'
import { datasetOf, mainVariableOf } from '../carte/model'
import { useModels, useSensors, useVariables } from '../carte/useCarteData'
import { RawTable } from './RawTable'
import { TrendDetail } from './TrendDetail'
import { VariableTile } from './VariableTile'
import {
  fillBuckets,
  hourSlots,
  latestValid,
  PERIODS,
  periodRange,
  sensorQuality,
  variableQuality,
  type Period,
} from './quality'
import { useLatestTime, usePeriodMeasurements, useTrends } from './useCapteursData'
import './CapteursPage.css'

const PERIOD_OPTIONS: SegmentedOption<Period>[] = [
  { value: '24h', label: '24 h' },
  { value: '7d', label: '7 j' },
  { value: '30d', label: '30 j' },
]

const DATASET_PHRASES: Record<string, string> = {
  UCI_AIR_QUALITY: "qualité de l'air",
  JENA_CLIMATE: 'climat',
}

const STATUS_LABELS: Record<SensorDto['status'], string> = {
  ACTIVE: 'Actif',
  INACTIVE: 'Inactif',
  MAINTENANCE: 'Maintenance',
}

function sensorOption(sensor: SensorDto): string {
  const phrase = DATASET_PHRASES[datasetOf(sensor) ?? '']
  return phrase ? `${sensor.code} · ${phrase}` : `${sensor.code} · ${sensor.name}`
}

export function CapteursPage() {
  const [params, setParams] = useSearchParams()
  const [period, setPeriod] = useState<Period>('7d')
  const [chosenVariable, setChosenVariable] = useState<{ sensor: string; code: string } | null>(null)
  const { enabled: technical } = useTechView()

  const sensorsQuery = useSensors()
  const variablesQuery = useVariables()
  const modelsQuery = useModels()
  const sensors = useMemo(() => [...(sensorsQuery.data ?? [])].sort((a, b) => a.code.localeCompare(b.code)), [sensorsQuery.data])
  const sensor = sensors.find((s) => s.code === params.get('capteur')) ?? sensors[0]

  const variables = useMemo(() => {
    const map = new Map<string, VariableDto>()
    for (const v of variablesQuery.data ?? []) map.set(v.code, v)
    return map
  }, [variablesQuery.data])

  const mainVariable = useMemo(() => {
    if (!sensor) return undefined
    const dataset = datasetOf(sensor)
    const model = modelsQuery.data?.find((m) => m.dataset.toUpperCase() === dataset && m.target)
    return mainVariableOf(sensor, model)
  }, [sensor, modelsQuery.data])

  const latestQuery = useLatestTime(sensor?.id)
  const latest = latestQuery.data?.time ?? undefined
  const range = useMemo(() => (latest === undefined ? undefined : periodRange(latest, period)), [latest, period])
  const spec = PERIODS[period]

  const measurementsQuery = usePeriodMeasurements(sensor, range)
  const { trends, loading: trendsLoading } = useTrends(sensor, period, range)
  const codes = sensor?.variableCodes ?? []
  const slots = useMemo(() => hourSlots(measurementsQuery.data ?? []), [measurementsQuery.data])

  const selected =
    (chosenVariable?.sensor === sensor?.id && codes.includes(chosenVariable?.code ?? '') ? chosenVariable?.code : undefined) ??
    (mainVariable && codes.includes(mainVariable) ? mainVariable : codes[0])

  const quality = range && measurementsQuery.data ? sensorQuality(slots, codes, range) : undefined
  const ratio = (count: number | undefined) => (quality && quality.expected ? (count ?? 0) / quality.expected : null)
  const replay = latestQuery.data?.replay ?? false

  const cells: StatCell[] = [
    {
      label: 'Statut',
      value: sensor ? STATUS_LABELS[sensor.status] : '—',
      caption: sensor ? `${sensor.code} · ${sensor.name}${technical && sensor.id ? ` · ${sensor.id}` : ''}` : undefined,
    },
    {
      label: 'Dernière mesure',
      value: latest !== undefined ? formatTime(latest, DATA_TIME_ZONE) : '—',
      caption: latest !== undefined ? `${formatDate(latest, DATA_TIME_ZONE)}${replay ? ' · rejeu' : ''}` : undefined,
    },
    {
      label: `Mesures sur ${spec.span}`,
      value: quality ? formatNumber(quality.valid, 0) : '—',
      caption: quality ? `sur ${formatNumber(quality.expected, 0)} attendues` : undefined,
    },
    { label: 'Valides', value: formatPercent(ratio(quality?.valid), 1), caption: 'dans la plage attendue' },
    {
      label: 'Manquantes',
      value: formatPercent(ratio(quality?.missing), 1),
      caption: quality
        ? `${quality.gaps} coupure${quality.gaps > 1 ? 's' : ''} · ${formatNumber(quality.gapHours, 0)} h au total`
        : undefined,
    },
    { label: 'Hors plage', value: formatPercent(ratio(quality?.outOfRange), 1), caption: 'exclues des moyennes' },
  ]

  const selectedVariable = selected ? variables.get(selected) : undefined
  const selectedRows = useMemo(
    () => (measurementsQuery.data ?? []).filter((r) => r.variableCode === selected),
    [measurementsQuery.data, selected],
  )
  const bucketsOf = (code: string) => (range ? fillBuckets(trends.get(code)?.points, range, spec.bucketMs) : [])

  return (
    <div className="capteurs-page">
      <PageHeader
        title="Capteurs"
        description="Historique des mesures et qualité des données"
        actions={
          <>
            <label className="capteurs-page__select">
              <span className="visually-hidden">Capteur</span>
              <select
                value={sensor?.code ?? ''}
                onChange={(event) => setParams({ capteur: event.target.value }, { replace: true })}
              >
                {sensors.map((s) => (
                  <option key={s.code} value={s.code}>
                    {sensorOption(s)}
                  </option>
                ))}
              </select>
            </label>
            <Segmented label="Période" options={PERIOD_OPTIONS} value={period} onChange={(value) => setPeriod(value)} />
            <TechSwitch />
          </>
        }
      />

      {sensorsQuery.isError ? <p className="capteurs-page__error">{sensorsQuery.error.message}</p> : null}

      <StatStrip cells={cells} label="Résumé du capteur" />

      <Panel className="capteurs-page__variables" aria-label="Variables mesurées">
        <div className="capteurs-page__panel-head">
          <h2>Variables mesurées</h2>
          <span>
            {codes.length} variables · dernière valeur et tendance sur {spec.span} · choisir une variable pour le détail
          </span>
        </div>
        <div className="capteurs-page__tiles">
          {codes.map((code) => {
            const variable = variables.get(code)
            const q = range ? variableQuality(slots.get(code), range) : undefined
            return (
              <VariableTile
                key={code}
                code={code}
                label={variable?.label ?? code}
                unit={variable?.unit ?? ''}
                latest={latestValid(slots.get(code))}
                buckets={bucketsOf(code)}
                validRatio={q && measurementsQuery.data ? q.valid / (q.expected || 1) : null}
                main={code === mainVariable}
                selected={code === selected}
                technical={technical}
                onSelect={() => sensor?.id && setChosenVariable({ sensor: sensor.id, code })}
              />
            )
          })}
        </div>
      </Panel>

      {selected ? (
        <TrendDetail
          label={selectedVariable?.label ?? selected}
          unit={selectedVariable?.unit ?? ''}
          spec={spec}
          buckets={bucketsOf(selected)}
          main={selected === mainVariable}
          loading={trendsLoading && !trends.has(selected)}
        />
      ) : null}

      {selected ? (
        <RawTable
          key={`${sensor?.id}-${selected}-${period}`}
          label={selectedVariable?.label ?? selected}
          code={selected}
          unit={selectedVariable?.unit ?? ''}
          missingCode={selectedVariable?.missingCode}
          rows={selectedRows}
          technical={technical}
          loading={measurementsQuery.isPending}
        />
      ) : null}
    </div>
  )
}
