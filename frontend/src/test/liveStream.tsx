import { act, type ReactNode } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import type { FetchEventSourceInit } from '@microsoft/fetch-event-source'
import { vi } from 'vitest'

/** Stands in for `fetchEventSource`: the test decides when the stream opens, drops or is refused. */
export function createFakeStream() {
  let drop: (error: Error) => void = () => {}
  let up = true
  const connect = async (_url: unknown, { onopen }: FetchEventSourceInit) => {
    await onopen?.(new Response(null, { status: up ? 200 : 503 }))
    await new Promise<void>((_, reject) => {
      drop = reject
    })
  }
  return {
    connect,
    stop() {
      up = false
      drop(new Error('dropped'))
    },
    start() {
      up = true
    },
  }
}

/** Mounts `children` with a fresh query client; `wait` lets timers, requests and effects run. */
export async function mount(children: ReactNode) {
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true)
  const container = document.createElement('div')
  const root = createRoot(container)
  const queryClient = new QueryClient({ defaultOptions: { queries: { staleTime: 15_000, retry: false } } })
  const advance = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms))
  // effects run when `act` ends, so the requests they start need a second step
  const wait = async (ms: number) => {
    await advance(ms)
    await advance(50)
  }
  await act(async () => root.render(<QueryClientProvider client={queryClient}>{children}</QueryClientProvider>))
  await wait(0)
  return { container, wait, unmount: () => act(async () => root.unmount()) }
}
