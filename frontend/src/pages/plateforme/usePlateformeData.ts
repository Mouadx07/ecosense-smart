import { useQuery } from '@tanstack/react-query'
import { api, ApiError } from '../../api/client'
import type { PlatformOverview, TraceSummary } from '../../api/types'

const REFETCH_MS = 10_000

export function usePlatformOverview() {
  return useQuery({
    queryKey: ['platform', 'overview'],
    queryFn: () => api.get<PlatformOverview>('/api/platform/overview'),
    refetchInterval: REFETCH_MS,
  })
}

/** Latest prediction trace; null when Zipkin has none yet (404). */
export function useLatestTrace() {
  return useQuery({
    queryKey: ['platform', 'trace'],
    queryFn: async () => {
      try {
        return await api.get<TraceSummary>('/api/platform/traces/latest')
      } catch (error) {
        if (error instanceof ApiError && error.status === 404) return null
        throw error
      }
    },
    refetchInterval: REFETCH_MS,
  })
}
