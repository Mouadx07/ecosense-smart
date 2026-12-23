import { useEffect, useState } from 'react'

export type Connection = 'first' | 'reconnected'

/** Tells a first connection from one that came back after a drop; `undefined` when nothing was opened. */
export function createConnectionTracker(): (connected: boolean) => Connection | undefined {
  let previous = false
  let opened = false
  return (connected) => {
    const opening = connected && !previous
    previous = connected
    if (!opening) return undefined
    const connection = opened ? 'reconnected' : 'first'
    opened = true
    return connection
  }
}

/** Calls `onConnect` each time a live stream opens, so the caller can pick up what it missed. */
export function useOnConnect(connected: boolean, onConnect: (connection: Connection) => void): void {
  const [track] = useState(createConnectionTracker)
  useEffect(() => {
    const connection = track(connected)
    if (connection) onConnect(connection)
  }, [track, connected, onConnect])
}
