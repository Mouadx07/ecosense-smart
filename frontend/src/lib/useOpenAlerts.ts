import { useContext } from 'react'
import { useQuery } from '@tanstack/react-query'
import { api } from '../api/client'
import type { AlertResponse } from '../api/types'
import { AlertStreamContext } from './alertStreamContext'

export const OPEN_ALERTS_KEY = ['alerts', { status: 'OPEN' }] as const

/** « À traiter » = status OPEN. The single source for the bell badge, the Alertes tile and the map pulse. */
export function useOpenAlerts() {
  const { connected } = useContext(AlertStreamContext)
  const query = useQuery({
    queryKey: OPEN_ALERTS_KEY,
    queryFn: () => api.get<AlertResponse[]>('/api/alerts', { status: 'OPEN' }),
  })
  const alerts = query.data ?? []
  return { alerts, count: alerts.length, isLoading: query.isLoading, error: query.error, connected }
}
