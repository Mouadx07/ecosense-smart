import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import type { EvaluationResponse, ModelType, PredictionCreateRequest, PredictionResponse } from '../../api/types'

export interface PredictionCall {
  prediction: PredictionResponse | null
  /** HTTP status of the call that returned this prediction. */
  status: number
  /** Request round trip measured by the browser. */
  roundTripMs: number
}

const LATEST_REFETCH_MS = 60_000

export const latestPredictionKey = (sensorId: string | undefined, model: ModelType) => ['predictions', sensorId, model, 'call'] as const

async function timed<T>(call: () => Promise<T>): Promise<{ result: T; roundTripMs: number }> {
  const started = performance.now()
  const result = await call()
  return { result, roundTripMs: performance.now() - started }
}

/** Latest prediction of one model for one sensor. */
export function useLatestPrediction(sensorId: string | undefined, model: ModelType) {
  return useQuery({
    queryKey: latestPredictionKey(sensorId, model),
    queryFn: async (): Promise<PredictionCall> => {
      const { result, roundTripMs } = await timed(() => api.get<PredictionResponse[]>('/api/predictions', { sensorId, model, size: 1 }))
      return { prediction: result[0] ?? null, status: 200, roundTripMs }
    },
    enabled: Boolean(sensorId),
    refetchInterval: LATEST_REFETCH_MS,
  })
}

export function useRunPrediction(sensorId: string | undefined, model: ModelType) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (): Promise<PredictionCall> => {
      const body: PredictionCreateRequest = { sensorId: sensorId as string, modelType: model }
      const { result, roundTripMs } = await timed(() => api.post<PredictionResponse>('/api/predictions', body))
      return { prediction: result, status: 201, roundTripMs }
    },
    onSuccess: (call) => {
      queryClient.setQueryData(latestPredictionKey(sensorId, model), call)
      void queryClient.invalidateQueries({ queryKey: ['predictions', sensorId], predicate: (q) => q.queryKey[3] !== 'call' })
      void queryClient.invalidateQueries({ queryKey: ['evaluation'] })
    },
  })
}

/** Production errors; the endpoint is ANALYST only. */
export function useEvaluation(enabled: boolean) {
  return useQuery({
    queryKey: ['evaluation'],
    queryFn: () => api.get<EvaluationResponse[]>('/api/predictions/evaluation'),
    enabled,
    staleTime: 60_000,
  })
}
