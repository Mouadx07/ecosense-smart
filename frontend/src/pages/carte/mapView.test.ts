import { describe, expect, it } from 'vitest'
import { clampPan, defaultView, fitMapView, type Rect } from './mapView'

const marker = { left: 32, right: 300, top: 32, bottom: 32 }

function boxesAt(view: { scale: number; x: number; y: number }, points: [number, number][]): Rect[] {
  return points.map(([px, py]) => {
    const x = view.x + view.scale * px
    const y = view.y + view.scale * py
    return { left: x - marker.left, top: y - marker.top, right: x + marker.right, bottom: y + marker.bottom }
  })
}

const intersects = (a: Rect, b: Rect) => a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

describe('fitMapView', () => {
  const points: [number, number][] = [
    [600, 190],
    [590, 580],
  ]

  it('keeps the default view when nothing is in the way and it already covers the area', () => {
    const view = fitMapView({ width: 1440, height: 900, points, marker, obstacles: [] })
    expect(view).toEqual(defaultView(1440))
  })

  it('enlarges the drawing until it covers a wide area', () => {
    const view = fitMapView({ width: 1920, height: 1000, points, marker, obstacles: [] })
    expect(view.scale).toBeGreaterThanOrEqual(1920 / 1440 - 0.01)
    expect(view.x).toBeLessThanOrEqual(0)
    expect(view.y).toBeLessThanOrEqual(0)
    expect(view.x + view.scale * 1440).toBeGreaterThanOrEqual(1920 - 1)
    expect(view.y + view.scale * 900).toBeGreaterThanOrEqual(1000 - 1)
  })

  it('moves or zooms out so markers clear the floating panels', () => {
    const width = 1280
    const height = 610
    const obstacles: Rect[] = [
      { left: 16, top: 16, right: 1264, bottom: 68 },
      { left: 16, top: 84, right: 68, bottom: 560 },
      { left: 868, top: 84, right: 1264, bottom: 594 },
      { left: 80, top: 478, right: 868, bottom: 594 },
    ]
    const view = fitMapView({ width, height, points, marker, obstacles })
    for (const box of boxesAt(view, points)) {
      expect(box.left).toBeGreaterThanOrEqual(0)
      expect(box.right).toBeLessThanOrEqual(width)
      expect(box.bottom).toBeLessThanOrEqual(height)
      for (const obstacle of obstacles) expect(intersects(box, obstacle)).toBe(false)
    }
    expect(view.scale).toBeLessThan(1)
  })
})

describe('clampPan', () => {
  const view = { scale: 1, x: -80, y: 0 }

  it('leaves a small drag as it is', () => {
    expect(clampPan({ x: 40, y: -60 }, view, 1280, 610)).toEqual({ x: 40, y: -60 })
  })

  it('shows at most a thin strip of background past the drawing', () => {
    expect(clampPan({ x: 5000, y: -5000 }, view, 1280, 610)).toEqual({ x: 96, y: 610 - 16 - 900 })
    expect(clampPan({ x: -5000, y: 5000 }, view, 1280, 610)).toEqual({ x: -96, y: 16 })
  })

  it('always allows the fitted position', () => {
    expect(clampPan({ x: 0, y: 0 }, { scale: 0.6, x: -50, y: 300 }, 1280, 610)).toEqual({ x: 0, y: 0 })
  })
})
