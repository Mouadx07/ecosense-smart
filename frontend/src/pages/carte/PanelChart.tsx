import type { SeriesPoint } from './useCarteData'
import { HOUR } from './useCarteData'
import type { ForecastValue } from './model'

const WIDTH = 348
const HEIGHT = 150
const PAD_Y = 10

interface PanelChartProps {
  main: boolean
  observed: SeriesPoint[]
  forecast: ForecastValue[]
  now: number
  threshold?: number
  label: string
}

function path(points: [number, number][]): string {
  return points.map(([x, y], i) => `${i ? 'L' : 'M'}${x.toFixed(1)},${y.toFixed(1)}`).join('')
}

/** Last 24 h observed, then the forecast drawn only through its real horizons, joined by straight dashed segments. */
export function PanelChart({ main, observed, forecast, now, threshold, label }: PanelChartProps) {
  const start = now - 24 * HOUR
  const end = Math.max(now + 24 * HOUR, ...forecast.map((p) => p.time))
  const past = observed.filter((p) => p.time >= start)
  const shownThreshold = main ? threshold : undefined

  const values: number[] = []
  for (const p of past) if (p.value !== null) values.push(p.value)
  for (const p of forecast) {
    values.push(p.value)
    if (main && p.lower !== null) values.push(p.lower)
    if (main && p.upper !== null) values.push(p.upper)
  }
  if (shownThreshold !== undefined) values.push(shownThreshold)
  const low = values.length ? Math.min(...values) : 0
  const high = values.length ? Math.max(...values) : 1
  const span = high - low || Math.abs(high) || 1
  const yMin = low - span * 0.08
  const yMax = high + span * 0.08

  const x = (t: number) => ((t - start) / (end - start)) * WIDTH
  const y = (v: number) => HEIGHT - PAD_Y - ((v - yMin) / (yMax - yMin)) * (HEIGHT - 2 * PAD_Y)

  const segments: [number, number][][] = []
  let current: [number, number][] = []
  for (const p of past) {
    if (p.value === null) {
      if (current.length) segments.push(current)
      current = []
    } else current.push([x(p.time), y(p.value)])
  }
  if (current.length) segments.push(current)

  const firstForecast = forecast[0]?.time ?? Infinity
  const anchor = [...past].reverse().find((p) => p.value !== null && p.time <= firstForecast)
  const head: [number, number][] = anchor && anchor.value !== null ? [[x(anchor.time), y(anchor.value)]] : []
  const forecastLine = [...head, ...forecast.map((p): [number, number] => [x(p.time), y(p.value)])]

  const banded = main ? forecast.filter((p) => p.lower !== null && p.upper !== null) : []
  const band = banded.length
    ? `${path([
        ...head,
        ...banded.map((p): [number, number] => [x(p.time), y(p.upper as number)]),
        ...banded.map((p): [number, number] => [x(p.time), y(p.lower as number)]).reverse(),
      ])}Z`
    : ''

  return (
    <svg className="panel-chart" viewBox={`0 0 ${WIDTH} ${HEIGHT}`} role="img" aria-label={label}>
      <rect x={x(now)} y={0} width={Math.max(WIDTH - x(now), 0)} height={HEIGHT} fill="var(--panel-2)" />
      {band ? <path d={band} fill="#1A1C21" /> : null}
      {shownThreshold !== undefined ? (
        <line x1={0} x2={WIDTH} y1={y(shownThreshold)} y2={y(shownThreshold)} stroke="var(--signal)" strokeWidth={1} strokeDasharray="3 3" />
      ) : null}
      <line x1={x(now)} x2={x(now)} y1={0} y2={HEIGHT} stroke="#3A3F47" />
      {segments.map((segment, i) => (
        <path key={i} d={path(segment)} fill="none" stroke="var(--text)" strokeWidth={1.5} strokeLinejoin="round" />
      ))}
      {forecastLine.length > 1 ? (
        <path d={path(forecastLine)} fill="none" stroke="var(--text)" strokeWidth={1.5} strokeDasharray="4 3" />
      ) : null}
      {head.length ? <circle cx={head[0][0]} cy={head[0][1]} r={3} fill="var(--panel-2)" stroke="var(--text)" strokeWidth={1.5} /> : null}
      {forecast.map((p) => {
        const above = shownThreshold !== undefined && p.horizon === 6 && p.value > shownThreshold
        return (
          <circle
            key={p.horizon}
            cx={x(p.time)}
            cy={y(p.value)}
            r={above ? 4 : 3}
            fill={above ? 'var(--signal)' : 'var(--panel-2)'}
            stroke={above ? 'var(--signal)' : 'var(--text)'}
            strokeWidth={1.5}
          />
        )
      })}
    </svg>
  )
}
