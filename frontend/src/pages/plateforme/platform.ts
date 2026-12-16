import type { ComponentStatus, KafkaTopicFlow, Resilience, TraceSpan } from '../../api/types'
import { formatNumber } from '../../lib/format'

/** `prediction-service` → `prediction`, as the diagram and the tables write it. */
export function shortName(name: string): string {
  return name.replace(/-service$/, '')
}

export function metricText(component: ComponentStatus): string | null {
  if (component.status === 'DOWN') return 'hors service'
  if (!component.metricLabel && !component.metricValue) return null
  return [component.metricLabel, component.metricValue ?? '—'].filter(Boolean).join(' ')
}

export function upCount(components: ComponentStatus[]): number {
  return components.filter((c) => c.status === 'UP').length
}

export function shortTraceId(traceId: string): string {
  return traceId.length > 12 ? `${traceId.slice(0, 6)}…${traceId.slice(-4)}` : traceId
}

export function formatMs(ms: number | null | undefined): string {
  if (typeof ms !== 'number' || !Number.isFinite(ms)) return '—'
  return `${formatNumber(ms, ms < 10 && ms % 1 !== 0 ? 1 : 0)} ms`
}

/** Four even steps of 1, 2 or 5 × 10ⁿ ms that cover the whole trace. */
export function traceAxis(durationMs: number): number[] {
  const target = Math.max(durationMs, 1) / 4
  const power = 10 ** Math.floor(Math.log10(target))
  const step = [1, 2, 5, 10].map((m) => m * power).find((s) => s >= target) ?? 10 * power
  return [0, 1, 2, 3, 4].map((i) => i * step)
}

export interface BarGeometry {
  left: number
  width: number
  labelInside: boolean
}

/** Percentages of the axis; the label goes inside the bar when the bar ends past 85 %. */
export function barGeometry(span: TraceSpan, axisMax: number): BarGeometry {
  const left = (span.startMs / axisMax) * 100
  const width = Math.max((span.durationMs / axisMax) * 100, 0.3)
  return { left, width, labelInside: left + width > 85 }
}

export function breakerText(state: Resilience['aiInferenceBreaker']): string {
  switch (state) {
    case 'CLOSED':
      return 'fermé'
    case 'OPEN':
      return 'ouvert'
    case 'HALF_OPEN':
      return 'semi-ouvert'
    default:
      return '—'
  }
}

/** Messages sent to a DLT never reached their consumer: they are the losses after commit. */
export function lossText(topics: KafkaTopicFlow[]): string {
  const known = topics.flatMap((t) => (typeof t.deadLetters === 'number' ? [t.deadLetters] : []))
  if (known.length === 0) return '—'
  const total = known.reduce((sum, n) => sum + n, 0)
  return `${formatNumber(total, 0)} perte${total > 1 ? 's' : ''}`
}

export function rateText(rate: number | null | undefined): string {
  if (typeof rate !== 'number') return '—'
  return formatNumber(rate, rate > 0 && rate < 10 && rate % 1 !== 0 ? 1 : 0)
}

export function consumersText(topic: KafkaTopicFlow): string {
  if (topic.topic === 'alert.raised' && topic.consumers.length === 0) return 'navigateurs'
  return topic.consumers.length ? topic.consumers.map(shortName).join(', ') : '—'
}
