// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createFakeStream, mount } from '../../test/liveStream'
import { useActivityFeed } from './useCarteData'

const { connect } = vi.hoisted(() => ({ connect: vi.fn() }))
vi.mock('@microsoft/fetch-event-source', () => ({ fetchEventSource: connect }))
vi.mock('../../auth/keycloak', () => ({ getValidToken: async () => 'token', refreshToken: async () => 'token' }))

function Feed() {
  const { events, connected } = useActivityFeed()
  return <p>{`${connected ? 'live' : 'offline'} · ${events.length}`}</p>
}

describe('useActivityFeed', () => {
  beforeEach(() => void vi.useFakeTimers())
  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('picks up the events missed during a drop, and only then', async () => {
    const stream = createFakeStream()
    connect.mockImplementation(stream.connect)
    let recent: object[] = []
    const fetchRecent = vi.fn(async () => Response.json(recent))
    vi.stubGlobal('fetch', fetchRecent)

    const { container, wait, unmount } = await mount(<Feed />)
    expect(container.textContent).toBe('live · 0')
    expect(fetchRecent).toHaveBeenCalledTimes(1)

    recent = [{ eventId: 'e1', type: 'OBSERVATION', occurredAt: '2005-03-15T23:00:00Z' }]
    stream.stop()
    await wait(10_000)
    expect(container.textContent).toBe('offline · 0')

    stream.start()
    await wait(5_100)
    expect(container.textContent).toBe('live · 1')
    expect(fetchRecent).toHaveBeenCalledTimes(2)
    await unmount()
  })
})
