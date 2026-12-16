import type { TraceSummary } from '../../api/types'
import { barGeometry, formatMs, shortName, traceAxis } from './platform'
import './TraceWaterfall.css'

const DEPTH_INDENT = 16

export function TraceWaterfall({ trace }: { trace: TraceSummary }) {
  const ticks = traceAxis(trace.durationMs)
  const axisMax = ticks[ticks.length - 1]
  return (
    <div className="waterfall">
      <div className="waterfall__inner">
        <div className="waterfall__axis" aria-hidden="true">
          {ticks.map((tick) => (
            <span key={tick}>{tick === 0 ? '0' : formatMs(tick)}</span>
          ))}
        </div>
        {trace.spans.map((span, i) => {
          const bar = barGeometry(span, axisMax)
          const labelLeft = bar.labelInside ? bar.left : bar.left + bar.width
          return (
            <div className="waterfall__row" key={`${i}-${span.service}-${span.operation}`}>
              <span className="waterfall__label" style={{ paddingLeft: span.depth * DEPTH_INDENT }}>
                <span className="waterfall__service">{shortName(span.service)}</span>
                <span className="waterfall__operation">{span.operation}</span>
              </span>
              <span className="waterfall__track">
                <span
                  className={`waterfall__bar waterfall__bar--${span.kind.toLowerCase()}`}
                  style={{ left: `${bar.left}%`, width: `${bar.width}%` }}
                />
                <span
                  className={`waterfall__duration${bar.labelInside ? ' waterfall__duration--inside' : ''}`}
                  style={{ left: `calc(${labelLeft}% + 6px)` }}
                >
                  {formatMs(span.durationMs)}
                </span>
              </span>
            </div>
          )
        })}
      </div>
    </div>
  )
}
