import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useQueries, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import type {
  ActivityEvent,
  AlertResponse,
  EvaluationResponse,
  MeasurementResponse,
  ModelInfo,
  PredictionResponse,
  SensorDto,
  TrendResponse,
  VariableDto,
} from '../../api/types'
import { createBatcher, createKeyedDebounce, createKeyedThrottle } from '../../lib/throttle'
import { useSse } from '../../lib/useSse'

export const HOUR = 3_600_000
const TREND_BLOCK = 6 * HOUR
const FEED_SIZE = 20

export const OBSERVATION_REFETCH_MS = 5_000
export const PREDICTION_REFETCH_DELAY_MS = 2_000
export const FEED_RENDER_MS = 500

export function useSensors() {
  return useQuery({
    queryKey: ['sensors'],
    queryFn: () => api.get<SensorDto[]>('/api/sensors'),
    staleTime: 5 * 60_000,
  })
}

export function useVariables() {
  return useQuery({
    queryKey: ['variables'],
    queryFn: () => api.get<VariableDto[]>('/api/variables'),
    staleTime: 30 * 60_000,
  })
}

export function useModels() {
  return useQuery({
    queryKey: ['models'],
    queryFn: () => api.get<ModelInfo[]>('/api/models'),
    staleTime: 30 * 60_000,
  })
}

export function useEvaluation() {
  return useQuery({
    queryKey: ['evaluation'],
    queryFn: () => api.get<EvaluationResponse[]>('/api/predictions/evaluation'),
    staleTime: 60_000,
  })
}

export interface ObservationRow {
  time: number
  /** Only VALID measurements; anything else is missing. */
  values: Record<string, number | null>
}

export function toRows(measurements: MeasurementResponse[]): ObservationRow[] {
  const byTime = new Map<number, ObservationRow>()
  for (const m of measurements) {
    const time = Date.parse(m.time)
    let row = byTime.get(time)
    if (!row) {
      row = { time, values: {} }
      byTime.set(time, row)
    }
    row.values[m.variableCode] = m.quality === 'VALID' && typeof m.value === 'number' ? m.value : null
  }
  return [...byTime.values()].sort((a, b) => b.time - a.time)
}

export interface LatestObservations {
  rows: ObservationRow[]
  updatedAt: number
}

/** Last few hourly rows of every sensor, newest first. */
export function useLatestObservations(sensors: SensorDto[]) {
  return useQueries({
    queries: sensors.map((sensor) => ({
      queryKey: ['observations', 'latest', sensor.id],
      queryFn: () =>
        api.get<MeasurementResponse[]>('/api/observations', {
          sensorId: sensor.id,
          size: Math.min(sensor.variableCodes.length * 8, 1000),
        }),
      enabled: Boolean(sensor.id),
    })),
    combine: (results) => {
      const map = new Map<string, LatestObservations>()
      results.forEach((result, i) => {
        const id = sensors[i]?.id
        if (id && result.data) map.set(id, { rows: toRows(result.data), updatedAt: result.dataUpdatedAt })
      })
      return map
    },
  })
}

export interface SeriesPoint {
  time: number
  value: number | null
}

/**
 * 48 h of hourly values ending at `latest`. The trend is loaded once per 6 h block of replayed time;
 * rows that arrive in between are appended from the latest-observation query.
 */
export function useSeries(sensorId: string | undefined, variable: string, latest: number | undefined, rows: ObservationRow[]) {
  const block = latest === undefined ? undefined : Math.floor(latest / TREND_BLOCK)
  const trend = useQuery({
    queryKey: ['observations', 'trend', sensorId, variable, block],
    queryFn: () =>
      api.get<TrendResponse>('/api/observations/trends', {
        sensorId,
        variable,
        from: new Date((block as number) * TREND_BLOCK - 48 * HOUR).toISOString(),
        to: new Date(((block as number) + 1) * TREND_BLOCK).toISOString(),
        bucket: '1h',
      }),
    enabled: Boolean(sensorId && variable) && block !== undefined,
    staleTime: Infinity,
    placeholderData: (previous) => (previous?.sensorId === sensorId && previous?.variableCode === variable ? previous : undefined),
  })

  return useMemo(() => {
    if (latest === undefined) return []
    const byTime = new Map<number, number | null>()
    for (const p of trend.data?.points ?? []) byTime.set(Date.parse(p.time), p.validRatio > 0 ? p.avg : null)
    for (const row of rows) if (variable in row.values) byTime.set(row.time, row.values[variable])
    const start = latest - 48 * HOUR
    return [...byTime.entries()]
      .filter(([time]) => time >= start && time <= latest)
      .sort(([a], [b]) => a - b)
      .map(([time, value]) => ({ time, value }))
  }, [trend.data, rows, variable, latest])
}

export function useSensorAlerts(sensorId: string | undefined, latest: number | undefined) {
  const block = latest === undefined ? undefined : Math.floor(latest / TREND_BLOCK)
  return useQuery({
    queryKey: ['alerts', 'window', sensorId, block],
    queryFn: () =>
      api.get<AlertResponse[]>('/api/alerts', {
        sensorId,
        from: new Date((block as number) * TREND_BLOCK - 48 * HOUR).toISOString(),
        to: new Date(((block as number) + 1) * TREND_BLOCK + 24 * HOUR).toISOString(),
        size: 500,
      }),
    enabled: Boolean(sensorId) && block !== undefined,
    placeholderData: (previous) => previous,
  })
}

/** Most recent prediction of any model, i.e. what the scheduler last produced. */
export function useLatestPredictions(sensors: SensorDto[]) {
  return useQueries({
    queries: sensors.map((sensor) => ({
      queryKey: ['predictions', sensor.id, 'latest'],
      queryFn: () => api.get<PredictionResponse[]>('/api/predictions', { sensorId: sensor.id, size: 1 }),
      enabled: Boolean(sensor.id),
    })),
    combine: (results) => {
      const map = new Map<string, PredictionResponse | null>()
      results.forEach((result, i) => {
        const id = sensors[i]?.id
        if (id && result.data) map.set(id, result.data[0] ?? null)
      })
      return map
    },
  })
}

export function usePredictions(requests: { sensorId: string; model: string }[]) {
  return useQueries({
    queries: requests.map(({ sensorId, model }) => ({
      queryKey: ['predictions', sensorId, model],
      queryFn: () => api.get<PredictionResponse[]>('/api/predictions', { sensorId, model, size: 1 }),
    })),
    combine: (results) => {
      const map = new Map<string, { prediction: PredictionResponse | null; loading: boolean }>()
      results.forEach((result, i) => {
        const request = requests[i]
        if (request) map.set(request.sensorId, { prediction: result.data?.[0] ?? null, loading: result.isLoading })
      })
      return map
    },
  })
}

export interface ActivityFeed {
  events: ActivityEvent[]
  /** Events received on the stream (they fade in); the initial list does not. */
  liveIds: ReadonlySet<string>
  connected: boolean
}

function mergeEvents(...lists: ActivityEvent[][]): ActivityEvent[] {
  const byId = new Map<string, ActivityEvent>()
  for (const list of lists) for (const event of list) if (!byId.has(event.eventId)) byId.set(event.eventId, event)
  return [...byId.values()].sort((a, b) => Date.parse(b.occurredAt) - Date.parse(a.occurredAt)).slice(0, FEED_SIZE)
}

/**
 * Recent activity then the live stream. Rows are rendered in batches; observations and predictions are
 * refetched per sensor with a throttle / debounce so a fast replay does not flood the APIs.
 */
export function useActivityFeed(): ActivityFeed {
  const queryClient = useQueryClient()
  const recent = useQuery({
    queryKey: ['activity', 'recent'],
    queryFn: () => api.get<ActivityEvent[]>('/api/activity/recent', { limit: FEED_SIZE }),
    staleTime: Infinity,
  })
  const [live, setLive] = useState<ActivityEvent[]>([])

  const schedulers = useMemo(
    () => ({
      batch: createBatcher<ActivityEvent>((items) => setLive((previous) => mergeEvents(items, previous)), FEED_RENDER_MS),
      observations: createKeyedThrottle(
        (sensorId) => void queryClient.invalidateQueries({ queryKey: ['observations', 'latest', sensorId] }),
        OBSERVATION_REFETCH_MS,
      ),
      predictions: createKeyedDebounce(
        (sensorId) => void queryClient.invalidateQueries({ queryKey: ['predictions', sensorId] }),
        PREDICTION_REFETCH_DELAY_MS,
      ),
    }),
    [queryClient],
  )

  useEffect(
    () => () => {
      schedulers.batch.cancel()
      schedulers.observations.cancel()
      schedulers.predictions.cancel()
    },
    [schedulers],
  )

  const onMessage = useCallback(
    (event: ActivityEvent) => {
      schedulers.batch.push(event)
      if (!event.sensorId) return
      if (event.type === 'OBSERVATION') schedulers.observations.call(event.sensorId)
      else schedulers.predictions.call(event.sensorId)
    },
    [schedulers],
  )

  const { connected } = useSse<ActivityEvent>('/api/activity/stream', { event: 'activity', onMessage })

  const connection = useRef({ previous: false, dropped: false })
  const { refetch } = recent
  useEffect(() => {
    const state = connection.current
    if (state.previous && !connected) state.dropped = true
    // after a drop, pick up what was missed; rows already shown stay until the answer arrives
    if (connected && !state.previous && state.dropped) void refetch()
    state.previous = connected
  }, [connected, refetch])

  const events = useMemo(() => mergeEvents(live, recent.data ?? []), [live, recent.data])
  const liveIds = useMemo(() => new Set(live.map((e) => e.eventId)), [live])
  return { events, liveIds, connected }
}

/** Re-renders every `intervalMs` for relative times. */
export function useNow(intervalMs = 1_000): number {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), intervalMs)
    return () => clearInterval(timer)
  }, [intervalMs])
  return now
}
