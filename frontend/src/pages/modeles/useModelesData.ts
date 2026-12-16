import { useQueries } from '@tanstack/react-query'
import { api } from '../../api/client'
import type { ModelType, PredictionResponse } from '../../api/types'
import { latencySummary, type LatencySummary } from './modelCard'

const LATENCY_SAMPLE = 100

/** Median latency of the last 100 predictions of each model, over the given sensors. */
export function useLatencies(sensorIds: string[], models: ModelType[]): Map<ModelType, LatencySummary> {
  const requests = models.flatMap((model) => sensorIds.map((sensorId) => ({ model, sensorId })))
  const results = useQueries({
    queries: requests.map(({ model, sensorId }) => ({
      queryKey: ['predictions', sensorId, model, 'latency'],
      queryFn: () => api.get<PredictionResponse[]>('/api/predictions', { sensorId, model, size: LATENCY_SAMPLE }),
      staleTime: 60_000,
    })),
  })
  const byModel = new Map<ModelType, LatencySummary>()
  for (const model of models) {
    const predictions = requests.flatMap((request, i) => (request.model === model ? (results[i].data ?? []) : []))
    byModel.set(model, latencySummary(predictions, LATENCY_SAMPLE))
  }
  return byModel
}
