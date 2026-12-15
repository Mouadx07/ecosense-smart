import type { ReactNode } from 'react'
import './SignalBanner.css'

interface SignalBannerProps {
  /** `predicted`: dashed border and hollow ring; `measured`: solid border and filled dot. */
  kind: 'predicted' | 'measured'
  children: ReactNode
  /** Numbers, shown in mono. */
  detail?: ReactNode
  action?: ReactNode
}

export function SignalBanner({ kind, children, detail, action }: SignalBannerProps) {
  return (
    <div className={`signal-banner signal-banner--${kind}`} role="status">
      <span className="signal-banner__icon" aria-hidden />
      <span className="signal-banner__text">{children}</span>
      {detail ? <span className="signal-banner__detail">{detail}</span> : null}
      {action ? <span className="signal-banner__action">{action}</span> : null}
    </div>
  )
}
