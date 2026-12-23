// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createFakeStream, mount } from '../test/liveStream'
import { AlertStreamProvider } from './AlertStream'
import { useOpenAlerts } from './useOpenAlerts'

const { connect } = vi.hoisted(() => ({ connect: vi.fn() }))
vi.mock('@microsoft/fetch-event-source', () => ({ fetchEventSource: connect }))
vi.mock('../auth/keycloak', () => ({ getValidToken: async () => 'token', refreshToken: async () => 'token' }))

function OpenAlerts() {
  const { count, error, connected } = useOpenAlerts()
  return <p>{`${connected ? 'live' : 'offline'} · ${error ? error.message : count}`}</p>
}

const page = (
  <AlertStreamProvider>
    <OpenAlerts />
  </AlertStreamProvider>
)

describe('AlertStreamProvider', () => {
  const stream = createFakeStream()
  const service = { up: true, alerts: [] as { id: string }[] }
  const fetchAlerts = vi.fn(async () =>
    service.up ? Response.json(service.alerts) : Response.json({ status: 503 }, { status: 503 }),
  )

  const stop = () => {
    service.up = false
    stream.stop()
  }
  const start = () => {
    service.up = true
    stream.start()
  }

  beforeEach(() => {
    vi.useFakeTimers()
    vi.stubGlobal('fetch', fetchAlerts)
    fetchAlerts.mockClear()
    connect.mockImplementation(stream.connect)
    service.alerts = []
    start()
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('shows an alert raised during an outage once the connection returns', async () => {
    const { container, wait, unmount } = await mount(page)
    expect(container.textContent).toBe('live · 0')
    expect(fetchAlerts).toHaveBeenCalledTimes(1)

    stop()
    await wait(60_000)
    expect(container.textContent).toBe('offline · 0')

    service.alerts = [{ id: 'a1' }]
    start()
    await wait(5_100)
    expect(container.textContent).toBe('live · 1')
    expect(fetchAlerts).toHaveBeenCalledTimes(2)
    await unmount()
  })

  it('recovers the lists of a page opened during the outage', async () => {
    stop()
    const { container, wait, unmount } = await mount(page)
    expect(container.textContent).toBe('offline · Alertes indisponibles pour le moment')

    service.alerts = [{ id: 'a1' }]
    start()
    await wait(5_100)
    expect(container.textContent).toBe('live · 1')
    await unmount()
  })
})
