import { useCallback, useMemo, useState } from 'react'
import type { ActivityEvent, ModelType, SensorDto } from '../../api/types'
import { DATASET_LABELS, STATION_DISPLAY, project } from '../../config/stationDisplay'
import { formatUnit } from '../../lib/format'
import { useOpenAlerts } from '../../lib/useOpenAlerts'
import { Button } from '../../ui'
import { ActivityFeed } from './ActivityFeed'
import { CarteHeader } from './CarteHeader'
import { LayerSwitch, Legend } from './LayerSwitch'
import { MapLayer } from './MapLayer'
import { NO_PAN, toScreen, useMapView, type Pan } from './mapView'
import {
  cardNumber,
  datasetOf,
  findModel,
  forecastOf,
  isModelType,
  mainVariableOf,
  markerState,
  variableRole,
} from './model'
import { StationMarker } from './StationMarker'
import { StationPanel } from './StationPanel'
import { TimeStrip } from './TimeStrip'
import {
  useActivityFeed,
  useEvaluation,
  useLatestObservations,
  useLatestPredictions,
  useModels,
  useNow,
  usePredictions,
  useSensorAlerts,
  useSensors,
  useSeries,
  useVariables,
} from './useCarteData'
import './CartePage.css'

const NO_SENSORS: SensorDto[] = []

export function CartePage() {
  const sensors = (useSensors().data ?? NO_SENSORS).filter((s): s is SensorDto & { id: string } => Boolean(s.id))
  const variables = useVariables().data
  const models = useModels().data
  const evaluation = useEvaluation().data
  const latestObservations = useLatestObservations(sensors)
  const latestPredictions = useLatestPredictions(sensors)
  const { alerts: openAlerts, count: openCount, connected: alertsConnected } = useOpenAlerts()
  const feed = useActivityFeed()
  const now = useNow()

  const [chosenId, setChosenId] = useState<string>()
  const [panelOpen, setPanelOpen] = useState(true)
  const [chosenVariable, setChosenVariable] = useState<string>()
  const [pan, setPan] = useState<Pan>(NO_PAN)
  const [modelOverride, setModelOverride] = useState<Record<string, ModelType>>({})

  const units = useMemo(() => new Map((variables ?? []).map((v) => [v.code, v.unit])), [variables])
  const unitOf = useCallback((code: string) => formatUnit(units.get(code)), [units])

  const stations = useMemo(
    () =>
      sensors.map((sensor) => {
        const dataset = datasetOf(sensor)
        const latest = latestPredictions.get(sensor.id)
        const defaultModel = isModelType(latest?.modelType) ? latest.modelType : undefined
        const model = modelOverride[sensor.id] ?? defaultModel
        const info = findModel(models, dataset, model) ?? models?.find((m) => m.dataset.toUpperCase() === dataset)
        return { sensor, dataset, defaultModel, model, info, mainVariable: mainVariableOf(sensor, info) }
      }),
    [sensors, latestPredictions, modelOverride, models],
  )

  const predictionRequests = useMemo(
    () => stations.flatMap((s) => (s.model ? [{ sensorId: s.sensor.id, model: s.model }] : [])),
    [stations],
  )
  const predictions = usePredictions(predictionRequests)

  const selected = stations.find((s) => s.sensor.id === chosenId) ?? stations[0]
  const variable =
    chosenVariable && selected?.sensor.variableCodes.includes(chosenVariable)
      ? chosenVariable
      : selected?.mainVariable ?? selected?.sensor.variableCodes[0] ?? ''

  const selectedRows = selected ? latestObservations.get(selected.sensor.id) : undefined
  const latestTime = selectedRows?.rows[0]?.time
  const series = useSeries(selected?.sensor.id, variable, latestTime, selectedRows?.rows ?? [])
  const windowAlerts = useSensorAlerts(selected?.sensor.id, latestTime).data ?? []

  const selectStation = (sensorId: string) => {
    const station = stations.find((s) => s.sensor.id === sensorId)
    setChosenId(sensorId)
    setPanelOpen(true)
    if (station && !station.sensor.variableCodes.includes(variable)) setChosenVariable(station.mainVariable)
  }

  const stationOf = useCallback(
    (event: ActivityEvent) => sensors.find((s) => s.id === event.sensorId)?.code ?? event.stationCode ?? '—',
    [sensors],
  )

  const points = useMemo(
    () =>
      sensors.flatMap((s) => {
        const display = STATION_DISPLAY[s.code]
        return display ? [project(display.lon, display.lat)] : []
      }),
    [sensors],
  )
  const { view, refFor } = useMapView(points)

  const variableCount = sensors.reduce((sum, s) => sum + s.variableCodes.length, 0)
  const selectedRole = selected ? variableRole(selected.sensor, variable, selected.mainVariable) : 'secondary'
  const panelRole = selectedRole === 'main' ? 'main' : 'secondary'
  const selectedPrediction = selected ? predictions.get(selected.sensor.id)?.prediction : undefined
  const selectedThreshold = selectedRole === 'main' ? cardNumber(selected?.info, 'threshold_p90') : undefined
  const selectedForecast = forecastOf(selectedPrediction ?? undefined, variable)
  const seriesValues = series.flatMap((p) => (p.value === null ? [] : [p.value]))
  const selectedEvaluation = evaluation?.find(
    (e) => e.modelType === selected?.model && e.variableCode === variable && e.horizonHours === 6,
  )

  return (
    <div className="carte">
      <div className="carte__map" ref={refFor('map')}>
        <MapLayer view={view} pan={pan} onPan={setPan}>
          {stations.map(({ sensor, info, mainVariable }) => {
            const display = STATION_DISPLAY[sensor.code]
            if (!display) return null
            const [x, y] = toScreen(view, project(display.lon, display.lat))
            const role = variableRole(sensor, variable, mainVariable)
            const sensorAlerts = openAlerts.filter((a) => a.sensorId === sensor.id)
            const state = markerState({
              role,
              probability: predictions.get(sensor.id)?.prediction?.exceedanceProbability,
              tau: cardNumber(info, 'tau_probability'),
              openAlert: sensorAlerts.length > 0,
              openEarlyWarning: sensorAlerts.some((a) => a.type === 'EARLY_WARNING'),
            })
            return (
              <StationMarker
                key={sensor.id}
                code={sensor.code}
                approximate={display.approximate}
                x={x}
                y={y}
                variable={variable}
                value={latestObservations.get(sensor.id)?.rows[0]?.values[variable]}
                unit={unitOf(variable)}
                state={state}
                selected={panelOpen && sensor.id === selected?.sensor.id}
                onSelect={() => selectStation(sensor.id)}
              />
            )
          })}
        </MapLayer>
      </div>

      <div className="carte__header" ref={refFor('header')}>
        <CarteHeader
          stations={new Set(sensors.map((s) => s.stationId)).size}
          variables={variableCount}
          openAlerts={openCount}
          connected={feed.connected && alertsConnected}
        />
      </div>

      {selected ? (
        <div className="carte__layers" ref={refFor('layers')}>
          <LayerSwitch
            variables={selected.sensor.variableCodes}
            mainVariable={selected.mainVariable}
            value={variable}
            onChange={setChosenVariable}
          />
          <Legend
            main={selectedRole === 'main'}
            unit={unitOf(variable)}
            threshold={selectedThreshold}
            min={seriesValues.length ? Math.min(...seriesValues) : undefined}
            max={seriesValues.length ? Math.max(...seriesValues) : undefined}
          />
          {pan.x !== 0 || pan.y !== 0 ? (
            <Button className="carte__recenter" onClick={() => setPan(NO_PAN)}>
              Recentrer la carte
            </Button>
          ) : null}
        </div>
      ) : null}

      {selected && panelOpen ? (
        <div className="carte__panel" ref={refFor('panel')}>
          <StationPanel
            sensor={selected.sensor}
            datasetLabel={selected.dataset ? DATASET_LABELS[selected.dataset] ?? selected.dataset : '—'}
            latestTime={latestTime}
            variable={variable}
            role={panelRole}
            mainVariable={selected.mainVariable}
            unitOf={unitOf}
            series={series}
            latestRow={selectedRows?.rows[0]}
            prediction={selectedPrediction}
            threshold={selectedThreshold}
            tau={cardNumber(selected.info, 'tau_probability')}
            earlyWarning={openAlerts.find((a) => a.sensorId === selected.sensor.id && a.type === 'EARLY_WARNING')}
            model={selected.model}
            modelIsDefault={!modelOverride[selected.sensor.id]}
            onModelChange={(model) => setModelOverride((o) => ({ ...o, [selected.sensor.id]: model }))}
            onModelReset={() =>
              setModelOverride((o) => {
                const next = { ...o }
                delete next[selected.sensor.id]
                return next
              })
            }
            evaluation={selectedEvaluation}
            updatedAt={selectedRows?.updatedAt ?? now}
            now={now}
            onClose={() => setPanelOpen(false)}
          />
        </div>
      ) : null}

      <div className="carte__feed" ref={refFor('feed')}>
        <ActivityFeed events={feed.events} liveIds={feed.liveIds} stationOf={stationOf} />
      </div>

      {latestTime !== undefined ? (
        <div className="carte__strip" ref={refFor('strip')}>
          <TimeStrip
            now={latestTime}
            observed={series}
            forecast={selectedForecast}
            threshold={selectedThreshold}
            alerts={windowAlerts}
            variable={variable}
            unit={unitOf(variable)}
          />
        </div>
      ) : null}
    </div>
  )
}
