import { useCallback, type ReactNode } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { useSse } from './useSse'
import type { AlertResponse } from '../api/types'
import { AlertStreamContext } from './alertStreamContext'

/** One `/api/alerts/stream` connection for the whole app; every alert event refreshes the alert queries. */
export function AlertStreamProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const onMessage = useCallback(
    (_alert: AlertResponse) => void queryClient.invalidateQueries({ queryKey: ['alerts'] }),
    [queryClient],
  )
  const { connected } = useSse<AlertResponse>('/api/alerts/stream', { event: 'alert', onMessage })
  return <AlertStreamContext.Provider value={{ connected }}>{children}</AlertStreamContext.Provider>
}
