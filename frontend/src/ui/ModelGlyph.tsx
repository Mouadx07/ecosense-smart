import type { ModelType } from '../api/types'
import { MODELS } from '../config/models'
import './ModelGlyph.css'

const SERIES: Record<ModelType, string> = {
  GRU: 'var(--series-gru)',
  TRANSFORMER: 'var(--series-transformer)',
  TRANSFORMER_MT: 'var(--series-mt)',
}

interface ModelGlyphProps {
  type: ModelType
  size?: number
  /** Use the surrounding text colour (segmented controls) instead of the series colour. */
  inherit?: boolean
}

/** GRU ●, Transformer ■, Multitâche ▲ — models differ by shape, not by colour. */
export function ModelGlyph({ type, size = 9, inherit }: ModelGlyphProps) {
  const color = inherit ? 'currentColor' : SERIES[type]
  const shape = MODELS[type].shape
  if (shape === 'triangle') {
    const half = Math.round(size * 0.58)
    return (
      <span
        className="model-glyph"
        aria-hidden
        style={{ borderLeft: `${half}px solid transparent`, borderRight: `${half}px solid transparent`, borderBottom: `${size}px solid ${color}` }}
      />
    )
  }
  return (
    <span
      className="model-glyph"
      aria-hidden
      style={{ width: size, height: size, background: color, borderRadius: shape === 'circle' ? '50%' : 0 }}
    />
  )
}

/** Glyph + model name, with « extension » after Multitâche. */
export function ModelName({ type, inherit }: { type: ModelType; inherit?: boolean }) {
  const model = MODELS[type]
  return (
    <span className="model-name">
      <ModelGlyph type={type} inherit={inherit} size={8} />
      {model.label}
      {model.extension ? <span className="model-name__extension">extension</span> : null}
    </span>
  )
}
