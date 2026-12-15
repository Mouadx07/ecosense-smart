import type { ReactNode } from 'react'
import { formatInterval, formatNumber, formatTime } from '../lib/format'
import { useElementWidth } from './useElementWidth'
import './ForecastChart.css'

const HOUR = 3_600_000

export interface ObservedPoint {
  time: number
  value: number | null
}

export interface ForecastPoint {
  time: number
  horizon: number
  value: number
  lower?: number | null
  upper?: number | null
}

interface ForecastChartProps {
  /** `main`: the model's target, with band, threshold and signal. `secondary`: dashed line and values only. */
  mode: 'main' | 'secondary'
  observed: ObservedPoint[]
  forecast: ForecastPoint[]
  now: number
  unit: string
  caption?: ReactNode
  note?: ReactNode
  /** Main mode only. `label` must say where the threshold comes from. */
  threshold?: { value: number; label: string }
  highlightHorizon?: number
  decimals?: number
  height?: number
}

const MARGIN = { top: 10, right: 0, bottom: 26, left: 28 }

function niceStep(range: number, count: number): number {
  const raw = range / count
  const magnitude = 10 ** Math.floor(Math.log10(raw))
  const normalized = raw / magnitude
  const nice = normalized <= 1 ? 1 : normalized <= 2 ? 2 : normalized <= 2.5 ? 2.5 : normalized <= 5 ? 5 : 10
  return nice * magnitude
}

function linePath(points: [number, number][]): string {
  return points.map(([x, y], i) => `${i === 0 ? 'M' : 'L'}${x.toFixed(1)},${y.toFixed(1)}`).join('')
}

function relativeHours(hours: number): string {
  return hours < 0 ? `−${-hours} h` : `+${hours} h`
}

export function ForecastChart({
  mode,
  observed,
  forecast,
  now,
  unit,
  caption,
  note,
  threshold,
  highlightHorizon = 6,
  decimals = 2,
  height = 340,
}: ForecastChartProps) {
  const { ref, width } = useElementWidth<HTMLDivElement>()
  const main = mode === 'main'
  const shownThreshold = main ? threshold : undefined

  const lastForecast = forecast.length ? forecast[forecast.length - 1].time : now + 24 * HOUR
  const start = observed.length ? observed[0].time : now - 48 * HOUR
  const end = Math.max(lastForecast, now + HOUR)

  const values: number[] = []
  for (const p of observed) if (p.value !== null) values.push(p.value)
  for (const p of forecast) {
    values.push(p.value)
    if (main && p.upper != null) values.push(p.upper)
    if (main && p.lower != null) values.push(p.lower)
  }
  if (shownThreshold) values.push(shownThreshold.value)
  const dataMin = values.length ? Math.min(...values) : 0
  const dataMax = values.length ? Math.max(...values) : 1
  const step = niceStep(Math.max(dataMax - Math.min(0, dataMin), 1e-9), 4)
  const yMin = dataMin >= 0 ? 0 : Math.floor(dataMin / step) * step
  const yMax = Math.ceil((dataMax * 1.05) / step) * step || step

  const plotLeft = MARGIN.left
  const plotRight = width - MARGIN.right
  const plotTop = MARGIN.top
  const plotBottom = height - MARGIN.bottom
  const x = (t: number) => plotLeft + ((t - start) / (end - start || 1)) * (plotRight - plotLeft)
  const y = (v: number) => plotBottom - ((v - yMin) / (yMax - yMin || 1)) * (plotBottom - plotTop)

  const yTicks: number[] = []
  for (let v = yMin; v <= yMax + step / 2; v += step) yTicks.push(Number(v.toFixed(10)))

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

  const anchor = [...observed].reverse().find((p) => p.value !== null)
  const forecastLine: [number, number][] = [
    ...(anchor && anchor.value !== null ? [[x(anchor.time), y(anchor.value)] as [number, number]] : []),
    ...forecast.map((p) => [x(p.time), y(p.value)] as [number, number]),
  ]

  const banded = main ? forecast.filter((p) => p.lower != null && p.upper != null) : []
  let band = ''
  if (banded.length) {
    const upper = banded.map((p): [number, number] => [x(p.time), y(p.upper as number)])
    const lower = banded.map((p): [number, number] => [x(p.time), y(p.lower as number)]).reverse()
    const head: [number, number][] = anchor && anchor.value !== null ? [[x(anchor.time), y(anchor.value)]] : []
    band = `${linePath([...head, ...upper, ...lower])}Z`
  }

  const highlight = forecast.find((p) => p.horizon === highlightHorizon)
  const highlightAbove = Boolean(highlight && shownThreshold && highlight.value > shownThreshold.value)

  const xLabels: { x: number; text: string }[] = []
  for (let h = -24; now + h * HOUR >= start - HOUR / 2; h -= 24) xLabels.push({ x: x(now + h * HOUR), text: relativeHours(h) })
  xLabels.reverse()
  xLabels.push({ x: x(now), text: formatTime(now) })
  for (const p of forecast) xLabels.push({ x: x(p.time), text: relativeHours(p.horizon) })
  const shownLabels = xLabels.filter((label, i) => i === 0 || label.x - xLabels[i - 1].x >= 44)

  const tooltipLeft = highlight ? x(highlight.time) + 16 : 0
  const tooltipFlip = tooltipLeft + 190 > width

  return (
    <figure className="forecast-chart">
      <figcaption className="forecast-chart__head">
        <span className="forecast-chart__caption">{caption}</span>
        <span className="forecast-chart__legend">
          <span><i className="legend-line" />Mesuré</span>
          <span><i className="legend-line legend-line--dashed" />Prévu</span>
          {main ? <span><i className="legend-band" />Intervalle 90 %</span> : null}
          {shownThreshold ? <span><i className="legend-line legend-line--threshold" />Seuil statistique P90</span> : null}
        </span>
      </figcaption>
      {note ? <p className="forecast-chart__note">{note}</p> : null}
      <div className="forecast-chart__plot" ref={ref}>
        <svg width={width} height={height} role="img" aria-label={typeof caption === 'string' ? caption : 'Prévision'}>
          <rect x={x(now)} y={plotTop} width={Math.max(plotRight - x(now), 0)} height={plotBottom - plotTop} fill="var(--panel-2)" />
          {yTicks.map((tick) => (
            <g key={tick}>
              <line x1={plotLeft} x2={plotRight} y1={y(tick)} y2={y(tick)} stroke="var(--hairline)" />
              <text x={0} y={y(tick) + 4} className="forecast-chart__axis">
                {formatNumber(tick, step < 1 ? 1 : 0)}
              </text>
            </g>
          ))}
          {band ? <path d={band} fill="var(--band)" /> : null}
          {shownThreshold ? (
            <g>
              <line
                x1={plotLeft}
                x2={plotRight}
                y1={y(shownThreshold.value)}
                y2={y(shownThreshold.value)}
                stroke="var(--signal)"
                strokeDasharray="4 4"
              />
              <text x={plotLeft + 2} y={y(shownThreshold.value) - 8} className="forecast-chart__threshold">
                {shownThreshold.label}
              </text>
            </g>
          ) : null}
          <line x1={x(now)} x2={x(now)} y1={plotTop} y2={plotBottom} stroke="#3A3F47" />
          <text x={x(now) - 8} y={plotTop + 16} textAnchor="end" className="forecast-chart__now">
            maintenant
          </text>
          {segments.map((segment, i) => (
            <path key={i} d={linePath(segment)} fill="none" stroke="var(--text)" strokeWidth={1.7} strokeLinejoin="round" />
          ))}
          {forecastLine.length > 1 ? (
            <path d={linePath(forecastLine)} fill="none" stroke="var(--text)" strokeWidth={1.6} strokeDasharray="6 4" />
          ) : null}
          {anchor && anchor.value !== null ? <circle cx={x(anchor.time)} cy={y(anchor.value)} r={3} fill="var(--text)" /> : null}
          {highlight ? (
            <circle
              cx={x(highlight.time)}
              cy={y(highlight.value)}
              r={6}
              fill="var(--panel-2)"
              stroke={highlightAbove ? 'var(--signal)' : 'var(--text)'}
              strokeWidth={2}
              strokeDasharray="3 2"
            />
          ) : null}
          {shownLabels.map((label, i) => (
            <text
              key={`${label.text}-${i}`}
              x={label.x}
              y={height - 6}
              textAnchor={i === 0 ? 'start' : i === shownLabels.length - 1 ? 'end' : 'middle'}
              className="forecast-chart__axis"
            >
              {label.text}
            </text>
          ))}
        </svg>
        {highlight ? (
          <div
            className="forecast-chart__tooltip"
            style={{
              left: tooltipFlip ? undefined : tooltipLeft,
              right: tooltipFlip ? width - x(highlight.time) + 16 : undefined,
              top: Math.max(plotTop, y(highlight.value) - 110),
            }}
          >
            <span className="forecast-chart__tooltip-label">
              Prévu à +{highlight.horizon} h · {formatTime(highlight.time)}
            </span>
            <span className={highlightAbove ? 'forecast-chart__tooltip-value is-signal' : 'forecast-chart__tooltip-value'}>
              {formatNumber(highlight.value, decimals)} {unit}
            </span>
            {main && highlight.lower != null && highlight.upper != null ? (
              <span className="forecast-chart__tooltip-interval">
                90 % : {formatInterval(highlight.lower, highlight.upper, decimals)}
              </span>
            ) : null}
          </div>
        ) : null}
      </div>
    </figure>
  )
}
