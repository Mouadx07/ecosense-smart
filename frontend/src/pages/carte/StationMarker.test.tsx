import { describe, expect, it } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { markerState, type MarkerInput } from './model'
import { PanelChart } from './PanelChart'
import { arcPath } from './geometry'
import { StationMarker } from './StationMarker'

const HOUR = 3_600_000

function render(input: MarkerInput, value: number | null = 3.62) {
  return renderToStaticMarkup(
    <StationMarker
      code="AIRQ-01"
      approximate
      x={550}
      y={577}
      variable={input.role === 'unmeasured' ? 'NO2' : 'CO'}
      value={value}
      unit="mg/m³"
      state={markerState(input)}
      selected={false}
      onSelect={() => {}}
    />,
  )
}

describe('StationMarker', () => {
  it('main variable with p ≥ τ: signal arc, chip and pulse while an early warning is open', () => {
    const html = render({ role: 'main', probability: 0.72, tau: 0.43, openAlert: true, openEarlyWarning: true })
    expect(html).toContain('station-marker--risky')
    expect(html).toContain('station-marker__arc')
    expect(html).toContain('station-marker__dot--signal')
    expect(html).toContain('station-marker__pulse')
    expect(html).toContain('p 0,72')
    expect(html).toContain('position approximative')
  })

  it('main variable with p < τ: grey arc, no orange at all', () => {
    const html = render({ role: 'main', probability: 0.12, tau: 0.43, openAlert: false, openEarlyWarning: false })
    expect(html).toContain('station-marker__arc')
    expect(html).not.toContain('risky')
    expect(html).not.toContain('signal')
    expect(html).not.toContain('chip')
    expect(html).not.toContain('pulse')
  })

  it('secondary variable: value only', () => {
    const html = render({ role: 'secondary', probability: 0.9, tau: 0.43, openAlert: true, openEarlyWarning: true }, 13.1)
    expect(html).toContain('station-marker--secondary')
    expect(html).toContain('13,1')
    expect(html).not.toContain('station-marker__arc')
    expect(html).not.toContain('signal')
    expect(html).not.toContain('pulse')
  })

  it('variable not measured: dimmed, no value, still a button', () => {
    const html = render({ role: 'unmeasured', openAlert: false, openEarlyWarning: false }, null)
    expect(html).toContain('station-marker--unmeasured')
    expect(html).toContain('non mesuré')
    expect(html).toContain('<button')
    expect(html).not.toContain('station-marker__value')
  })

  it('shows a missing measurement as manquant', () => {
    expect(render({ role: 'secondary', openAlert: false, openEarlyWarning: false }, null)).toContain('manquant')
  })
})

describe('arcPath', () => {
  it('starts at 12 o’clock and covers the share of the circle', () => {
    expect(arcPath(0)).toBeNull()
    expect(arcPath(0.25)).toBe('M32,6A26,26 0 0 1 58.00,32.00')
    expect(arcPath(0.75)).toContain(' 0 1 1 ')
    expect(arcPath(1)?.match(/A/g)).toHaveLength(2)
  })
})

describe('PanelChart forecast', () => {
  it('draws the forecast only through the real horizons, as straight dashed segments', () => {
    const now = Date.UTC(2004, 2, 11, 17)
    const observed = Array.from({ length: 25 }, (_, i) => ({ time: now - (24 - i) * HOUR, value: 2 + (i % 3) * 0.1 }))
    const forecast = [1, 6, 24].map((h) => ({ horizon: h, time: now + h * HOUR, value: 3 + h / 10, lower: null, upper: null }))
    const html = renderToStaticMarkup(<PanelChart main={false} observed={observed} forecast={forecast} now={now} label="CO" />)
    const dashed = html.match(/<path d="([^"]+)"[^>]*stroke-dasharray="4 3"/)
    expect(dashed).not.toBeNull()
    const vertices = (dashed?.[1] ?? '').match(/[ML]/g)
    expect(vertices).toHaveLength(4)
    expect(dashed?.[1]).not.toMatch(/[CQSA]/)
    expect(html).not.toContain('var(--signal)')
  })
})
