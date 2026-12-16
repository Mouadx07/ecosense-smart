import { describe, expect, it } from 'vitest'
import type { ComponentStatus, TraceSpan } from '../../api/types'
import { barGeometry, breakerText, lossText, metricText, shortTraceId, traceAxis, upCount } from './platform'

const component = (overrides: Partial<ComponentStatus>): ComponentStatus => ({
  name: 'prediction-service',
  kind: 'SERVICE',
  port: 8082,
  status: 'UP',
  ...overrides,
})

const span = (startMs: number, durationMs: number): TraceSpan => ({
  service: 'prediction',
  operation: 'op',
  depth: 1,
  startMs,
  durationMs,
  kind: 'HTTP',
})

describe('platform', () => {
  it('writes the metric, or hors service when down', () => {
    expect(metricText(component({ metricLabel: 'p95', metricValue: '4 ms' }))).toBe('p95 4 ms')
    expect(metricText(component({ metricLabel: 'p95', metricValue: null }))).toBe('p95 —')
    expect(metricText(component({}))).toBeNull()
    expect(metricText(component({ status: 'DOWN', metricLabel: 'p95', metricValue: '4 ms' }))).toBe('hors service')
  })

  it('counts only components that are up', () => {
    expect(upCount([component({}), component({ status: 'DOWN' }), component({ status: 'UNKNOWN' })])).toBe(1)
  })

  it('builds a 0–40 ms axis for a 38 ms trace', () => {
    expect(traceAxis(38)).toEqual([0, 10, 20, 30, 40])
    expect(traceAxis(7)).toEqual([0, 2, 4, 6, 8])
    expect(traceAxis(120)).toEqual([0, 50, 100, 150, 200])
  })

  it('puts the label inside bars that end past 85 %', () => {
    expect(barGeometry(span(0, 38), 40).labelInside).toBe(true)
    expect(barGeometry(span(26, 6), 40)).toEqual({ left: 65, width: 15, labelInside: false })
  })

  it('shortens the trace id', () => {
    expect(shortTraceId('4f1a9e0123456789abcdc92b')).toBe('4f1a9e…c92b')
  })

  it('names breaker states and sums dead letters', () => {
    expect(breakerText('OPEN')).toBe('ouvert')
    expect(breakerText('UNKNOWN')).toBe('—')
    expect(lossText([{ topic: 'a', consumers: [], deadLetters: 0 }])).toBe('0 perte')
    expect(lossText([{ topic: 'a', consumers: [], deadLetters: null }])).toBe('—')
  })
})
