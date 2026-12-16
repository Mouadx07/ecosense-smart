import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import type { ImportJobResponse, SensorDto, VariableDto } from '../../api/types'
import { isRunning } from './importJob'

const POLL_MS = 1_000

function replaceById<T extends { id?: string }>(items: T[] | undefined, saved: T): T[] | undefined {
  return items?.map((item) => (item.id === saved.id ? saved : item))
}

export function useSaveSensor() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (sensor: SensorDto) => api.put<SensorDto>(`/api/sensors/${sensor.id}`, sensor),
    onSuccess: (saved) => {
      client.setQueryData<SensorDto[]>(['sensors'], (sensors) => replaceById(sensors, saved))
      void client.invalidateQueries({ queryKey: ['sensors'] })
    },
  })
}

export function useSaveVariable() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (variable: VariableDto) => api.put<VariableDto>(`/api/variables/${variable.id}`, variable),
    onSuccess: (saved) => {
      client.setQueryData<VariableDto[]>(['variables'], (variables) => replaceById(variables, saved))
      void client.invalidateQueries({ queryKey: ['variables'] })
    },
  })
}

export function useStartImport() {
  return useMutation({
    mutationFn: ({ file, sensorCode }: { file: File; sensorCode: string }) => {
      const body = new FormData()
      body.append('file', file)
      body.append('sensorCode', sensorCode)
      return api.post<ImportJobResponse>('/api/data/import', body)
    },
  })
}

/** Polls every second until the job is done or failed. */
export function useImportJob(jobId: string | undefined, initial: ImportJobResponse | undefined) {
  return useQuery({
    queryKey: ['import-job', jobId],
    queryFn: () => api.get<ImportJobResponse>(`/api/data/import/${jobId}`),
    enabled: Boolean(jobId),
    placeholderData: initial,
    refetchInterval: (query) => (isRunning(query.state.data ?? initial) ? POLL_MS : false),
  })
}
