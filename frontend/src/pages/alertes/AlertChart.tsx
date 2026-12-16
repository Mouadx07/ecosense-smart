import { HOUR } from '../carte/useCarteData'
import type { ObservedPoint } from '../../ui'
import { useElementWidth } from '../../ui/useElementWidth'

export interface PredictedMark {
  time: number
  value: number
  /** Hours between the anchor measurement and the predicted time. */
  horizon: number
}

interface AlertChartProps {
  observed: ObservedPoint[]
  /** The moment the alert looks from: the forecast anchor, or the measurement itself. */
  reference: number
  predicted?: PredictedMark
  threshold?: number
  label: string
  height?: number
}

const PAD = 8

function path(points: [number, number][]): string {
  return points.map(([x, y], i) => `${i === 0 ? 'M' : 'L'}${x.toFixed(1)},${y.toFixed(1)}`).join('')
}

/** Measurements 24 h either side of the event, the predicted point and the threshold. */
export function AlertChart({ observed, reference, predicted, threshold, label, height = 170 }: AlertChartProps) {
  const { ref, width } = useElementWidth<HTMLDivElement>(480)
  const start = reference - 24 * HOUR
  const end = Math.max(reference + 24 * HOUR, (predicted?.time ?? 0) + HOUR)

  const values = observed.flatMap((p) => (p.value === null ? [] : [p.value]))
  if (predicted) values.push(predicted.value)
  if (threshold !== undefined) values.push(threshold)
  const min = values.length ? Math.min(...values) : 0
  const max = values.length ? Math.max(...values) : 1
  const span = max - min || Math.abs(max) || 1
  const yMin = min - span * 0.12
  const yMax = max + span * 0.12

  const x = (t: number) => ((t - start) / (end - start)) * width
  const y = (v: number) => PAD + (1 - (v - yMin) / (yMax - yMin)) * (height - 2 * PAD)

  const segments: [number, number][][] = []
  let current: [number, number][] = []
  for (const p of observed) {
    if (p.value === null) {
      if (current.length) segments.push(current)
      current = []
    } else {
      current.push([x(p.time), y(p.value)])
    }
  }
  if (current.length) segments.push(current)

  const anchorTime = predicted ? predicted.time - predicted.horizon * HOUR : reference
  const anchor = [...observed].reverse().find((p) => p.value !== null && p.time <= anchorTime)
  const above = predicted !== undefined && threshold !== undefined && predicted.value > threshold

  return (
    <div className="alert-chart" ref={ref}>
      <svg width={width} height={height} role="img" aria-label={label}>
        <rect x={x(reference)} y={0} width={Math.max(width - x(reference), 0)} height={height} fill="var(--panel-2)" />
        {threshold !== undefined ? (
          <line x1={0} x2={width} y1={y(threshold)} y2={y(threshold)} stroke="var(--signal)" strokeDasharray="3 3" />
        ) : null}
        {segments.map((segment, i) => (
          <path key={i} d={path(segment)} fill="none" stroke="var(--text)" strokeWidth={1.6} strokeLinejoin="round" />
        ))}
        {predicted && anchor && anchor.value !== null ? (
          <path
            d={path([
              [x(anchor.time), y(anchor.value)],
              [x(predicted.time), y(predicted.value)],
            ])}
            fill="none"
            stroke="var(--text)"
            strokeWidth={1.6}
            strokeDasharray="4 3"
          />
        ) : null}
        {predicted ? (
          <circle cx={x(predicted.time)} cy={y(predicted.value)} r={4} fill={above ? 'var(--signal)' : 'var(--text)'} />
        ) : null}
        <line x1={x(reference)} x2={x(reference)} y1={0} y2={height} stroke="#3A3F47" />
      </svg>
    </div>
  )
}
