import type { ForecastValue } from './model'
import type { SeriesPoint } from './useCarteData'

export const CENTER = 32
export const RADIUS = 26

/** Arc from 12 o'clock, clockwise, covering `share` of the circle. */
export function arcPath(share: number, radius = RADIUS, center = CENTER): string | null {
  if (share <= 0) return null
  const top = `M${center},${center - radius}`
  if (share >= 0.999) {
    return `${top}A${radius},${radius} 0 1 1 ${center},${center + radius}A${radius},${radius} 0 1 1 ${center},${center - radius}`
  }
  const angle = share * 2 * Math.PI
  const x = center + radius * Math.sin(angle)
  const y = center - radius * Math.cos(angle)
  return `${top}A${radius},${radius} 0 ${share > 0.5 ? 1 : 0} 1 ${x.toFixed(2)},${y.toFixed(2)}`
}

export interface Reading {
  time: number
  value: number
  horizon?: number
}

/** The real point closest to `time`: an observed hour or one of the forecast horizons, never an interpolation. */
export function readingAt(time: number, observed: SeriesPoint[], forecast: ForecastValue[]): Reading | undefined {
  let best: Reading | undefined
  const consider = (candidate: Reading) => {
    if (!best || Math.abs(candidate.time - time) < Math.abs(best.time - time)) best = candidate
  }
  for (const p of observed) if (p.value !== null) consider({ time: p.time, value: p.value })
  for (const p of forecast) consider({ time: p.time, value: p.value, horizon: p.horizon })
  return best
}

