import { useEffect, useRef, useState } from 'react'
import { fetchEventSource } from '@microsoft/fetch-event-source'
import { apiUrl } from '../api/client'
import { getValidToken, refreshToken } from '../auth/keycloak'

const MIN_DELAY_MS = 1_000
const MAX_DELAY_MS = 30_000

class StreamClosed extends Error {}
class Unauthorized extends Error {}

interface Options<T> {
  /** SSE event name sent by the service (`alert`, `activity`). */
  event: string
  onMessage: (data: T) => void
  enabled?: boolean
}

/**
 * Subscribes to a server-sent event stream with the bearer token and reconnects with backoff.
 * Each attempt takes a fresh token; a 401 forces a refresh before the next attempt.
 */
export function useSse<T>(path: string, { event, onMessage, enabled = true }: Options<T>): { connected: boolean } {
  const [connected, setConnected] = useState(false)
  const handler = useRef(onMessage)

  useEffect(() => {
    handler.current = onMessage
  }, [onMessage])

  useEffect(() => {
    if (!enabled) return
    const controller = new AbortController()
    let delay = MIN_DELAY_MS
    let timer: ReturnType<typeof setTimeout> | undefined

    const connect = async (forceRefresh: boolean) => {
      let unauthorized = false
      try {
        const token = forceRefresh ? await refreshToken() : await getValidToken()
        await fetchEventSource(apiUrl(path), {
          signal: controller.signal,
          openWhenHidden: true,
          headers: { Authorization: `Bearer ${token}`, Accept: 'text/event-stream' },
          async onopen(response) {
            if (response.status === 401) throw new Unauthorized()
            if (!response.ok) throw new Error(`stream ${response.status}`)
            delay = MIN_DELAY_MS
            setConnected(true)
          },
          onmessage(message) {
            if (message.event !== event || !message.data) return
            handler.current(JSON.parse(message.data) as T)
          },
          onclose() {
            throw new StreamClosed()
          },
          onerror(error) {
            throw error
          },
        })
      } catch (error) {
        unauthorized = error instanceof Unauthorized
      }
      if (controller.signal.aborted) return
      setConnected(false)
      timer = setTimeout(() => void connect(unauthorized), delay)
      delay = Math.min(delay * 2, MAX_DELAY_MS)
    }

    void connect(false)
    return () => {
      controller.abort()
      clearTimeout(timer)
      setConnected(false)
    }
  }, [path, event, enabled])

  return { connected }
}
