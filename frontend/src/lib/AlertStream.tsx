import { useCallback, type ReactNode } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { useOnConnect, type Connection } from './reconnect'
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

  // alerts raised during a drop were not streamed; a page opened during the outage only has failed lists to reload
  const onConnect = useCallback(
    (connection: Connection) =>
      void queryClient.invalidateQueries({
        queryKey: ['alerts'],
        predicate: (query) => connection === 'reconnected' || query.state.status === 'error',
      }),
    [queryClient],
  )
  useOnConnect(connected, onConnect)

  return <AlertStreamContext.Provider value={{ connected }}>{children}</AlertStreamContext.Provider>
}
