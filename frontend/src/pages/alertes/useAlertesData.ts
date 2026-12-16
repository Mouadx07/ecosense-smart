import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import type { AlertResponse, AlertRuleResponse, MeasurementResponse } from '../../api/types'
import { useOpenAlerts } from '../../lib/useOpenAlerts'
import { HOUR } from '../carte/useCarteData'

const LIST_SIZE = 500
const WINDOW_PAGE_SIZE = 1000
const WINDOW_MAX_PAGES = 3

function useStatusList(status: 'ACKNOWLEDGED' | 'RESOLVED') {
  return useQuery({
    queryKey: ['alerts', { status }],
    queryFn: () => api.get<AlertResponse[]>('/api/alerts', { status, size: LIST_SIZE }),
  })
}

/** The three status lists; « À traiter » shares its cache with the bell and the map. */
export function useAlertLists() {
  const open = useOpenAlerts()
  const acknowledged = useStatusList('ACKNOWLEDGED')
  const resolved = useStatusList('RESOLVED')
  return {
    open: open.alerts,
    acknowledged: acknowledged.data ?? [],
    resolved: resolved.data ?? [],
    connected: open.connected,
    isLoading: open.isLoading || acknowledged.isLoading || resolved.isLoading,
    error: open.error ?? acknowledged.error ?? resolved.error,
  }
}

/** Full alert with its history; the list entry is shown while it loads. */
export function useAlertDetail(id: string | undefined, fromList: AlertResponse | undefined) {
  return useQuery({
    queryKey: ['alerts', 'detail', id],
    queryFn: () => api.get<AlertResponse>(`/api/alerts/${id}`),
    enabled: Boolean(id),
    placeholderData: fromList,
  })
}

/** Rule names and parameters; the endpoint is ANALYST only. */
export function useAlertRules(enabled: boolean) {
  return useQuery({
    queryKey: ['alert-rules'],
    queryFn: () => api.get<AlertRuleResponse[]>('/api/alert-rules'),
    enabled,
    staleTime: 5 * 60_000,
  })
}

/** Raw rows of the sensor 24 h either side of the event. */
export function useEventWindow(sensorId: string | undefined, eventTime: string | undefined) {
  const center = eventTime ? new Date(eventTime).getTime() : undefined
  return useQuery({
    queryKey: ['observations', 'alert-window', sensorId, center],
    queryFn: async () => {
      const c = center as number
      const rows: MeasurementResponse[] = []
      for (let page = 0; page < WINDOW_MAX_PAGES; page++) {
        const chunk = await api.get<MeasurementResponse[]>('/api/observations', {
          sensorId,
          from: new Date(c - 24 * HOUR).toISOString(),
          to: new Date(c + 24 * HOUR).toISOString(),
          page,
          size: WINDOW_PAGE_SIZE,
        })
        rows.push(...chunk)
        if (chunk.length < WINDOW_PAGE_SIZE) break
      }
      return rows
    },
    enabled: Boolean(sensorId && center !== undefined && Number.isFinite(center)),
    staleTime: 60_000,
  })
}

/** Kept by the page so the outcome survives the detail panel re-rendering on live updates. */
export function useAcknowledge() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => api.patch<AlertResponse>(`/api/alerts/${id}/acknowledge`, {}),
    onSuccess: (alert, id) => queryClient.setQueryData(['alerts', 'detail', id], alert),
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: ['alerts'] })
    },
  })
}
