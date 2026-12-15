import './LiveDot.css'

/** Static dot, no pulse: « Direct » while the stream is up, « Hors ligne » otherwise. */
export function LiveDot({ connected }: { connected: boolean }) {
  return (
    <span className={connected ? 'live-dot' : 'live-dot live-dot--offline'} role="status">
      <span className="live-dot__dot" aria-hidden />
      {connected ? 'Direct' : 'Hors ligne'}
    </span>
  )
}
