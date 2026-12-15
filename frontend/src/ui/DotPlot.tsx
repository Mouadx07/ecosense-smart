import type { ModelType } from '../api/types'
import { MODELS, MODEL_ORDER } from '../config/models'
import { formatNumber } from '../lib/format'
import { ModelGlyph } from './ModelGlyph'
import './DotPlot.css'

export interface DotPlotRow {
  label: string
  values: { model: ModelType; value: number | null }[]
  /** Reference values (e.g. a baseline), drawn as thin ticks. */
  references?: number[]
}

interface DotPlotProps {
  rows: DotPlotRow[]
  domain: [number, number]
  ticks: number[]
  decimals?: number
  legend?: boolean
}

export function DotPlot({ rows, domain, ticks, decimals = 2, legend = true }: DotPlotProps) {
  const [min, max] = domain
  const pct = (value: number) => `${(((value - min) / (max - min || 1)) * 100).toFixed(2)}%`
  const models = MODEL_ORDER.filter((model) => rows.some((row) => row.values.some((v) => v.model === model)))

  return (
    <div className="dot-plot">
      {rows.map((row) => (
        <div key={row.label} className="dot-plot__row">
          <span className="dot-plot__label">{row.label}</span>
          <div className="dot-plot__track">
            {row.references?.map((ref, i) => (
              <span key={i} className="dot-plot__reference" style={{ left: pct(ref) }} />
            ))}
            {row.values.map(({ model, value }) =>
              value === null ? null : (
                <span
                  key={model}
                  className="dot-plot__mark"
                  style={{ left: pct(value) }}
                  title={`${MODELS[model].label} ${formatNumber(value, decimals)}`}
                >
                  <ModelGlyph type={model} size={11} />
                </span>
              ),
            )}
          </div>
        </div>
      ))}
      <div className="dot-plot__ticks">
        {ticks.map((tick, i) => (
          <span
            key={tick}
            style={{ left: pct(tick), transform: i === 0 ? 'none' : i === ticks.length - 1 ? 'translateX(-100%)' : 'translateX(-50%)' }}
          >
            {formatNumber(tick, decimals)}
          </span>
        ))}
      </div>
      {legend ? (
        <div className="dot-plot__legend">
          {models.map((model) => (
            <span key={model}>
              <ModelGlyph type={model} size={9} />
              {MODELS[model].label}
              {MODELS[model].extension ? ' (extension)' : ''}
            </span>
          ))}
        </div>
      ) : null}
    </div>
  )
}
