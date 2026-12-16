import { useQueries, useQuery } from '@tanstack/react-query'
import { api } from '../../api/client'
import type { MeasurementResponse, SensorDto, TrendResponse } from '../../api/types'
import { DAY, HOUR, PERIODS, type Period, type Range } from './quality'

const PAGE_SIZE = 1000
/** 30 days × 8 variables of hourly rows fit in 6 pages; older rows past the cap are dropped. */
const MAX_PAGES = 8
const LATEST_REFETCH_MS = 60_000
/** Data older than this is the simulator replaying the dataset, not a live station. */
const REPLAY_AGE_MS = 2 * DAY

export function useLatestTime(sensorId: string | undefined) {
  return useQuery({
    queryKey: ['observations', 'latest-time', sensorId],
    queryFn: async () => {
      const rows = await api.get<MeasurementResponse[]>('/api/observations', { sensorId, size: 1 })
      if (!rows[0]) return null
      const time = Date.parse(rows[0].time)
      return { time, replay: Date.now() - time > REPLAY_AGE_MS }
    },
    enabled: Boolean(sensorId),
    refetchInterval: LATEST_REFETCH_MS,
  })
}

/** Every raw row of the sensor over the period, newest first. */
export function usePeriodMeasurements(sensor: SensorDto | undefined, range: Range | undefined) {
  return useQuery({
    queryKey: ['observations', 'period', sensor?.id, range?.from, range?.to],
    queryFn: async () => {
      const r = range as Range
      const expected = Math.ceil(((r.to - r.from) / HOUR) * (sensor as SensorDto).variableCodes.length)
      const rows: MeasurementResponse[] = []
      for (let page = 0; page < MAX_PAGES; page++) {
        const chunk = await api.get<MeasurementResponse[]>('/api/observations', {
          sensorId: sensor?.id,
          from: new Date(r.from).toISOString(),
          to: new Date(r.to).toISOString(),
          page,
          size: PAGE_SIZE,
        })
        rows.push(...chunk)
        if (chunk.length < PAGE_SIZE || (page + 1) * PAGE_SIZE >= expected * 2) break
      }
      return rows
    },
    enabled: Boolean(sensor?.id && range),
    staleTime: 5 * 60_000,
    placeholderData: (previous, previousQuery) => (previousQuery?.queryKey[2] === sensor?.id ? previous : undefined),
  })
}

/** One trend per variable of the sensor; the detail chart reads the selected one from the same cache. */
export function useTrends(sensor: SensorDto | undefined, period: Period, range: Range | undefined) {
  const codes = sensor?.variableCodes ?? []
  return useQueries({
    queries: codes.map((code) => ({
      queryKey: ['observations', 'trend', sensor?.id, code, PERIODS[period].bucket, range?.from, range?.to],
      queryFn: () =>
        api.get<TrendResponse>('/api/observations/trends', {
          sensorId: sensor?.id,
          variable: code,
          from: new Date((range as Range).from).toISOString(),
          to: new Date((range as Range).to).toISOString(),
          bucket: PERIODS[period].bucket,
        }),
      enabled: Boolean(sensor?.id && range),
      staleTime: 5 * 60_000,
      placeholderData: (previous: TrendResponse | undefined) => previous,
    })),
    combine: (results) => {
      const map = new Map<string, TrendResponse>()
      results.forEach((result, i) => {
        const data = result.data
        if (data && data.sensorId === sensor?.id && data.variableCode === codes[i] && data.bucket === PERIODS[period].bucket) map.set(codes[i], data)
      })
      return { trends: map, loading: results.some((r) => r.isPending && r.fetchStatus !== 'idle') }
    },
  })
}
