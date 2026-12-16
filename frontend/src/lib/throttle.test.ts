import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createBatcher, createKeyedDebounce, createKeyedThrottle } from './throttle'

beforeEach(() => {
  vi.useFakeTimers()
})

afterEach(() => {
  vi.useRealTimers()
})

describe('createBatcher', () => {
  it('hands over everything received during the interval in one call', () => {
    const flush = vi.fn()
    const batcher = createBatcher<number>(flush, 500)
    for (let i = 0; i < 50; i++) batcher.push(i)
    expect(flush).not.toHaveBeenCalled()
    vi.advanceTimersByTime(500)
    expect(flush).toHaveBeenCalledTimes(1)
    expect(flush.mock.calls[0][0]).toHaveLength(50)
  })

  it('renders at most once per interval under a steady stream', () => {
    const flush = vi.fn()
    const batcher = createBatcher<number>(flush, 500)
    for (let ms = 0; ms < 2_000; ms += 20) {
      batcher.push(ms)
      vi.advanceTimersByTime(20)
    }
    expect(flush).toHaveBeenCalledTimes(4)
  })

  it('drops pending items on cancel', () => {
    const flush = vi.fn()
    const batcher = createBatcher<number>(flush, 500)
    batcher.push(1)
    batcher.cancel()
    vi.advanceTimersByTime(1_000)
    expect(flush).not.toHaveBeenCalled()
  })
})

describe('createKeyedThrottle', () => {
  it('runs at once, then once at the end of the interval, per key', () => {
    const fn = vi.fn()
    const throttle = createKeyedThrottle(fn, 5_000)
    throttle.call('a')
    throttle.call('a')
    throttle.call('a')
    throttle.call('b')
    expect(fn.mock.calls).toEqual([['a'], ['b']])
    vi.advanceTimersByTime(4_999)
    expect(fn).toHaveBeenCalledTimes(2)
    vi.advanceTimersByTime(1)
    expect(fn.mock.calls).toEqual([['a'], ['b'], ['a']])
  })

  it('never runs a key more than once per interval', () => {
    const fn = vi.fn()
    const throttle = createKeyedThrottle(fn, 5_000)
    for (let ms = 0; ms < 20_000; ms += 100) {
      throttle.call('a')
      vi.advanceTimersByTime(100)
    }
    // 0, 5 s, 10 s, 15 s, 20 s
    expect(fn).toHaveBeenCalledTimes(5)
  })
})

describe('createKeyedDebounce', () => {
  it('runs once the key has been quiet for the delay', () => {
    const fn = vi.fn()
    const debounce = createKeyedDebounce(fn, 2_000)
    debounce.call('a')
    vi.advanceTimersByTime(1_500)
    debounce.call('a')
    debounce.call('b')
    vi.advanceTimersByTime(1_999)
    expect(fn).not.toHaveBeenCalled()
    vi.advanceTimersByTime(1)
    expect(fn.mock.calls).toEqual([['a'], ['b']])
  })

  it('cancels pending runs', () => {
    const fn = vi.fn()
    const debounce = createKeyedDebounce(fn, 2_000)
    debounce.call('a')
    debounce.cancel()
    vi.advanceTimersByTime(5_000)
    expect(fn).not.toHaveBeenCalled()
  })
})
