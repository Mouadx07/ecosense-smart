import { TrendingUp } from 'lucide-react'
import type { AlertType } from '../api/types'
import { alertTypeLabel } from '../lib/labels'
import './AlertGlyph.css'

/** Shape tells the alert type; severity is written as text elsewhere. */
export function AlertGlyph({ type }: { type: AlertType | string }) {
  const label = alertTypeLabel(type)
  switch (type) {
    case 'THRESHOLD':
      return <span className="alert-glyph alert-glyph--measured" role="img" aria-label={label} />
    case 'EARLY_WARNING':
      return <span className="alert-glyph alert-glyph--predicted" role="img" aria-label={label} />
    case 'OUTLIER':
      return (
        <span className="alert-glyph alert-glyph--sigma" role="img" aria-label={label}>
          σ
        </span>
      )
    case 'MODEL_DRIFT':
      return (
        <span className="alert-glyph alert-glyph--icon" role="img" aria-label={label}>
          <TrendingUp size={14} strokeWidth={1.8} aria-hidden />
        </span>
      )
    default:
      return <span className="alert-glyph" role="img" aria-label={label} />
  }
}
