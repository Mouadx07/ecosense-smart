import { describe, expect, it } from 'vitest'
import { createConnectionTracker } from './reconnect'

describe('createConnectionTracker', () => {
  it('does not take the first connection for a return', () => {
    const track = createConnectionTracker()
    expect([false, false, true].map(track)).toEqual([undefined, undefined, 'first'])
  })

  it('reports every return after a drop, once', () => {
    const track = createConnectionTracker()
    expect([true, false, false, true, true, false, true].map(track)).toEqual([
      'first',
      undefined,
      undefined,
      'reconnected',
      undefined,
      undefined,
      'reconnected',
    ])
  })
})
