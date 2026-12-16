import { useEffect, useRef, useState } from 'react'
import { Pause, Play } from 'lucide-react'
import type { AlertResponse } from '../../api/types'
import { DATA_TIME_ZONE } from '../../config/stationDisplay'
import { formatDateHour, formatTime } from '../../lib/format'
import { Segmented } from '../../ui'
import { useElementWidth } from '../../ui/useElementWidth'
import { readingAt } from './geometry'
import { formatValue, type ForecastValue } from './model'
import { HOUR, type SeriesPoint } from './useCarteData'
import './TimeStrip.css'

const AREA_HEIGHT = 28
type Speed = '1' | '10'

function dayLabel(time: number, withMonth: boolean): string {
  const parts: Record<string, string> = {}
  const options: Intl.DateTimeFormatOptions = { weekday: 'short', day: 'numeric', timeZone: DATA_TIME_ZONE }
  if (withMonth) options.month = 'long'
  for (const part of new Intl.DateTimeFormat('fr-FR', options).formatToParts(new Date(time))) parts[part.type] = part.value
  return [parts.weekday, parts.day, parts.month].filter(Boolean).join(' ')
}

interface TimeStripProps {
  now: number
  observed: SeriesPoint[]
  forecast: ForecastValue[]
  threshold?: number
  alerts: AlertResponse[]
  variable: string
  unit: string
}

export function TimeStrip({ now, observed, forecast, threshold, alerts, variable, unit }: TimeStripProps) {
  const { ref, width } = useElementWidth<HTMLDivElement>(600)
  const [cursor, setCursor] = useState<number | null>(null)
  const [playing, setPlaying] = useState(false)
  const [speed, setSpeed] = useState<Speed>('1')
  const start = now - 48 * HOUR
  const end = now + 24 * HOUR
  const cursorRef = useRef(cursor)
  useEffect(() => {
    cursorRef.current = cursor
  }, [cursor])

  useEffect(() => {
    if (!playing) return
    let frame = 0
    let last = performance.now()
    const hoursPerSecond = Number(speed)
    const tick = (timestamp: number) => {
      const next = (cursorRef.current ?? start) + ((timestamp - last) / 1000) * hoursPerSecond * HOUR
      last = timestamp
      if (next >= end) {
        setCursor(end)
        setPlaying(false)
        return
      }
      setCursor(next)
      frame = requestAnimationFrame(tick)
    }
    frame = requestAnimationFrame(tick)
    return () => cancelAnimationFrame(frame)
  }, [playing, speed, start, end])

  const toggle = () => {
    if (playing) setPlaying(false)
    else {
      if (cursor === null || cursor >= end) setCursor(start)
      setPlaying(true)
    }
  }

  const x = (t: number) => ((t - start) / (end - start)) * width
  const values = [...observed.flatMap((p) => (p.value === null ? [] : [p.value])), ...forecast.map((p) => p.value)]
  if (threshold !== undefined) values.push(threshold)
  const low = Math.min(0, ...values)
  const high = Math.max(...values, 1e-9) * 1.1
  const y = (v: number) => AREA_HEIGHT - ((v - low) / (high - low || 1)) * AREA_HEIGHT

  const area = (points: [number, number][]) =>
    points.length > 1
      ? `M${points[0][0].toFixed(1)},${AREA_HEIGHT}${points.map(([px, py]) => `L${px.toFixed(1)},${py.toFixed(1)}`).join('')}L${points[points.length - 1][0].toFixed(1)},${AREA_HEIGHT}Z`
      : ''

  const observedAreas: string[] = []
  let run: [number, number][] = []
  for (const p of observed) {
    if (p.value === null) {
      observedAreas.push(area(run))
      run = []
    } else run.push([x(p.time), y(p.value)])
  }
  observedAreas.push(area(run))

  const anchor = [...observed].reverse().find((p) => p.value !== null)
  const forecastPoints: [number, number][] = [
    ...(anchor && anchor.value !== null ? [[x(anchor.time), y(anchor.value)] as [number, number]] : []),
    ...forecast.filter((p) => p.time <= end).map((p): [number, number] => [x(p.time), y(p.value)]),
  ]

  const shown = cursor ?? now
  const reading = cursor === null ? undefined : readingAt(cursor, observed, forecast)
  const ticks = alerts
    .map((alert) => ({ id: alert.id, time: Date.parse(alert.eventTime), critical: alert.severity === 'CRITICAL' }))
    .filter((tick) => tick.time >= start && tick.time <= end)

  const labels = [
    { time: start, text: dayLabel(start, true), anchor: 'start' },
    { time: now - 24 * HOUR, text: dayLabel(now - 24 * HOUR, false), anchor: 'middle' },
    { time: now, text: 'maintenant', anchor: 'middle', strong: true },
    { time: now + 6 * HOUR, text: '+6 h', anchor: 'middle' },
    { time: end, text: '+24 h', anchor: 'end' },
  ]

  return (
    <section className="time-strip" aria-label="Chronologie sur 72 h">
      <button
        type="button"
        className="time-strip__play"
        aria-label={playing ? 'Mettre en pause' : 'Lire les 72 h'}
        onClick={toggle}
      >
        {playing ? <Pause size={14} fill="currentColor" aria-hidden /> : <Play size={14} fill="currentColor" aria-hidden />}
      </button>
      <div className="time-strip__body">
        <div className="time-strip__track" ref={ref}>
          {ticks.map((tick) => (
            <span
              key={tick.id}
              className={tick.critical ? 'time-strip__tick is-critical' : 'time-strip__tick'}
              style={{ left: x(tick.time) - 1 }}
            />
          ))}
          <svg className="time-strip__area" width={width} height={AREA_HEIGHT} aria-hidden>
            {observedAreas.filter(Boolean).map((d, i) => (
              <path key={i} d={d} fill="#1A1C21" />
            ))}
            {forecastPoints.length > 1 ? (
              <>
                <path d={area(forecastPoints)} fill="#1A1C21" />
                <path
                  d={forecastPoints.map(([px, py], i) => `${i ? 'L' : 'M'}${px.toFixed(1)},${py.toFixed(1)}`).join('')}
                  fill="none"
                  stroke="var(--muted)"
                  strokeDasharray="4 3"
                />
              </>
            ) : null}
            <rect x={x(now)} y={0} width={Math.max(width - x(now), 0)} height={AREA_HEIGHT} fill="var(--panel-2)" opacity={0.55} />
            {threshold !== undefined ? (
              <line x1={0} x2={width} y1={y(threshold)} y2={y(threshold)} stroke="var(--signal)" strokeDasharray="4 4" />
            ) : null}
          </svg>
          <span className="time-strip__playhead" style={{ left: x(shown) - 1 }}>
            <span className="time-strip__chip">{formatTime(shown, DATA_TIME_ZONE)}</span>
          </span>
        </div>
        <div className="time-strip__labels" aria-hidden>
          {labels.map((label) => (
            <span
              key={label.text}
              className={`time-strip__label time-strip__label--${label.anchor}${label.strong ? ' is-strong' : ''}`}
              style={{ left: x(label.time) }}
            >
              {label.text}
            </span>
          ))}
        </div>
        <p className="time-strip__reading" aria-live="polite">
          {reading
            ? `${formatDateHour(reading.time, DATA_TIME_ZONE)} · ${variable} ${formatValue(reading.value)} ${unit} · ${reading.horizon ? `prévu +${reading.horizon} h` : 'mesuré'}`
            : null}
        </p>
      </div>
      <div className="time-strip__speed">
        <span>vitesse</span>
        <Segmented<Speed>
          label="Vitesse de lecture"
          value={speed}
          onChange={setSpeed}
          options={[
            { value: '1', label: '×1' },
            { value: '10', label: '×10' },
          ]}
        />
      </div>
    </section>
  )
}
