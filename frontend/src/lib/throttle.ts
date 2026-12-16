type Timer = ReturnType<typeof setTimeout>

export interface Batcher<T> {
  push: (item: T) => void
  cancel: () => void
}

/** Collects items and hands them over in one call at most every `intervalMs`. */
export function createBatcher<T>(flush: (items: T[]) => void, intervalMs: number): Batcher<T> {
  let pending: T[] = []
  let timer: Timer | undefined
  return {
    push(item) {
      pending.push(item)
      if (timer !== undefined) return
      timer = setTimeout(() => {
        timer = undefined
        const items = pending
        pending = []
        flush(items)
      }, intervalMs)
    },
    cancel() {
      clearTimeout(timer)
      timer = undefined
      pending = []
    },
  }
}

export interface KeyedScheduler {
  call: (key: string) => void
  cancel: () => void
}

/** Runs `fn(key)` at most once per `intervalMs` for each key: immediately when idle, otherwise once at the end of the interval. */
export function createKeyedThrottle(fn: (key: string) => void, intervalMs: number): KeyedScheduler {
  const lastRun = new Map<string, number>()
  const timers = new Map<string, Timer>()
  const run = (key: string) => {
    timers.delete(key)
    lastRun.set(key, Date.now())
    fn(key)
  }
  return {
    call(key) {
      if (timers.has(key)) return
      const elapsed = Date.now() - (lastRun.get(key) ?? -Infinity)
      if (elapsed >= intervalMs) run(key)
      else timers.set(key, setTimeout(() => run(key), intervalMs - elapsed))
    },
    cancel() {
      timers.forEach((timer) => clearTimeout(timer))
      timers.clear()
    },
  }
}

/** Runs `fn(key)` once `delayMs` after the last call for that key. */
export function createKeyedDebounce(fn: (key: string) => void, delayMs: number): KeyedScheduler {
  const timers = new Map<string, Timer>()
  return {
    call(key) {
      clearTimeout(timers.get(key))
      timers.set(
        key,
        setTimeout(() => {
          timers.delete(key)
          fn(key)
        }, delayMs),
      )
    },
    cancel() {
      timers.forEach((timer) => clearTimeout(timer))
      timers.clear()
    },
  }
}
