import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { MAP_HEIGHT, MAP_WIDTH } from '../../config/stationDisplay'

/** Screen position of the map drawing: `screen = (x, y) + scale × map point`. */
export interface MapView {
  scale: number
  x: number
  y: number
}

export interface Rect {
  left: number
  top: number
  right: number
  bottom: number
}

/** Extent of a marker around its point, in screen pixels (the circle on the left, the label on the right). */
export interface MarkerExtent {
  left: number
  top: number
  right: number
  bottom: number
}

export interface FitInput {
  width: number
  height: number
  points: [number, number][]
  marker: MarkerExtent
  obstacles: Rect[]
  /** Free space kept between a marker and a panel or the edge. */
  gap?: number
  minScale?: number
}

const SCALE_STEP = 0.05
const MAX_SCALE = 2
const MOVE_STEP = 4

/** Screen position of a point of the 1440 × 900 drawing. */
export function toScreen(view: MapView, [x, y]: [number, number]): [number, number] {
  return [view.x + view.scale * x, view.y + view.scale * y]
}

/** Offset the user dragged the map by, on top of the fitted view. */
export interface Pan {
  x: number
  y: number
}

export const NO_PAN: Pan = { x: 0, y: 0 }

/** How much empty background may show past the drawing's edge once the map is dragged to its limit. */
export const PAN_MARGIN = 16

/**
 * Stops the drawing's edges at `PAN_MARGIN` from the map area's edges: a drawing larger than the area
 * keeps covering it, a smaller one stays inside it. The fitted position itself is always allowed.
 */
export function clampPan(pan: Pan, view: MapView, width: number, height: number, margin = PAN_MARGIN): Pan {
  const axis = (value: number, offset: number, size: number, extent: number) => {
    const towardStart = margin - offset
    const towardEnd = extent - margin - offset - size
    return Math.min(Math.max(value, Math.min(towardStart, towardEnd, 0)), Math.max(towardStart, towardEnd, 0))
  }
  return {
    x: axis(pan.x, view.x, view.scale * MAP_WIDTH, width),
    y: axis(pan.y, view.y, view.scale * MAP_HEIGHT, height),
  }
}

/** The drawing centred horizontally and pinned to the top, at full size: the framing the fit starts from. */
export function defaultView(width: number): MapView {
  return { scale: 1, x: (width - MAP_WIDTH) / 2, y: 0 }
}

function overlap(a: Rect, b: Rect): number {
  const w = Math.min(a.right, b.right) - Math.max(a.left, b.left)
  const h = Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top)
  return w > 0 && h > 0 ? w * h : 0
}

/**
 * Smallest change from the default view (largest scale first, then shortest move) that keeps every
 * marker and its label inside the map area and clear of the floating panels. Scales from the one
 * where the drawing covers the whole area are tried first, so no empty background shows around it;
 * smaller ones only when the markers would not fit otherwise.
 */
export function fitMapView({ width, height, points, marker, obstacles, gap = 12, minScale = 0.55 }: FitInput): MapView {
  const base = defaultView(width)
  if (points.length === 0 || width <= 0 || height <= 0) return base

  const cx = width / 2
  const cy = height / 2
  const xs = points.map((p) => p[0])
  const ys = points.map((p) => p[1])
  const minX = Math.min(...xs)
  const maxX = Math.max(...xs)
  const minY = Math.min(...ys)
  const maxY = Math.max(...ys)

  let best: { view: MapView; covered: number } | undefined

  const cover = Math.max(width / MAP_WIDTH, height / MAP_HEIGHT)
  const maxScale = Math.min(Math.max(1, cover), MAX_SCALE)

  for (let scale = maxScale; scale >= minScale - 1e-9; scale -= SCALE_STEP) {
    const covering = scale >= cover - 1e-9
    // zooming out around the middle of the screen keeps the default framing as far as possible
    const wantX = cx + scale * (base.x - cx)
    const wantY = cy + scale * (base.y - cy)
    let fromX = gap + marker.left - scale * minX
    let toX = width - gap - marker.right - scale * maxX
    let fromY = gap + marker.top - scale * minY
    let toY = height - gap - marker.bottom - scale * maxY
    if (covering) {
      fromX = Math.max(fromX, width - scale * MAP_WIDTH)
      toX = Math.min(toX, 0)
      fromY = Math.max(fromY, height - scale * MAP_HEIGHT)
      toY = Math.min(toY, 0)
    }
    if (fromX > toX || fromY > toY) continue

    let bestAtScale: { view: MapView; covered: number; distance: number } | undefined
    for (const x of candidates(fromX, toX, wantX)) {
      for (const y of candidates(fromY, toY, wantY)) {
        let covered = 0
        for (const [px, py] of points) {
          const sx = x + scale * px
          const sy = y + scale * py
          const box = {
            left: sx - marker.left - gap,
            top: sy - marker.top - gap,
            right: sx + marker.right + gap,
            bottom: sy + marker.bottom + gap,
          }
          for (const obstacle of obstacles) covered += overlap(box, obstacle)
        }
        const distance = Math.hypot(x - wantX, y - wantY)
        if (!bestAtScale || covered < bestAtScale.covered || (covered === bestAtScale.covered && distance < bestAtScale.distance)) {
          bestAtScale = { view: { scale, x, y }, covered, distance }
        }
      }
    }
    if (!bestAtScale) continue
    if (bestAtScale.covered === 0) return round(bestAtScale.view)
    if (!best || bestAtScale.covered < best.covered) best = bestAtScale
  }
  return best ? round(best.view) : base
}

/** Every step of the range, plus the wanted position itself when it is reachable. */
function candidates(from: number, to: number, want: number): number[] {
  const values = [Math.min(Math.max(want, from), to)]
  for (let v = from; v <= to; v += MOVE_STEP) values.push(v)
  return values
}

function round(view: MapView): MapView {
  return { scale: view.scale, x: Math.round(view.x), y: Math.round(view.y) }
}

const FALLBACK_LABEL_WIDTH = 240
const MARKER_RADIUS = 32
const LABEL_OFFSET = 66

type Slot = 'map' | 'header' | 'layers' | 'panel' | 'feed' | 'strip'

/**
 * Places the map drawing so the station markers stay visible next to the panels floating over it.
 * `refFor('map')` goes on the map area, the other slots on the panels; the app shell rail is found by class.
 */
export function useMapView(points: [number, number][]) {
  const [view, setView] = useState<MapView>(() => defaultView(MAP_WIDTH))
  const [version, setVersion] = useState(0)
  const bump = useCallback(() => setVersion((v) => v + 1), [])
  const elements = useRef(new Map<Slot, HTMLElement>())
  const callbacks = useRef(new Map<Slot, (element: HTMLElement | null) => void>())
  const observer = useRef<ResizeObserver | null>(null)
  const observed = useRef<Element[]>([])
  const signature = useRef('')

  const refFor = useCallback(
    (slot: Slot) => {
      let callback = callbacks.current.get(slot)
      if (!callback) {
        callback = (element) => {
          if (element) elements.current.set(slot, element)
          else elements.current.delete(slot)
          bump()
        }
        callbacks.current.set(slot, callback)
      }
      return callback
    },
    [bump],
  )

  useEffect(() => {
    observer.current = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(bump)
    observed.current = []
    window.addEventListener('resize', bump)
    return () => {
      window.removeEventListener('resize', bump)
      observer.current?.disconnect()
    }
  }, [bump])

  useLayoutEffect(() => {
    const root = elements.current.get('map')
    if (!root) return
    const panels = [...elements.current.entries()].filter(([slot]) => slot !== 'map').map(([, e]) => e)
    const rail = document.querySelector('.app-shell__rail')
    if (rail) panels.push(rail as HTMLElement)
    const labels = Array.from(root.querySelectorAll<HTMLElement>('.station-marker__label'))

    const watched = [root, ...panels, ...labels]
    if (observer.current && (watched.length !== observed.current.length || watched.some((e, i) => e !== observed.current[i]))) {
      observer.current.disconnect()
      for (const e of watched) observer.current.observe(e)
      observed.current = watched
    }

    const origin = root.getBoundingClientRect()
    const rects: Rect[] = panels.map((e) => {
      const r = e.getBoundingClientRect()
      return { left: r.left - origin.left, top: r.top - origin.top, right: r.right - origin.left, bottom: r.bottom - origin.top }
    })
    const labelWidth = labels.length ? Math.max(...labels.map((l) => l.offsetWidth)) : FALLBACK_LABEL_WIDTH
    const labelHeight = labels.length ? Math.max(...labels.map((l) => l.offsetHeight)) : 0
    const half = Math.max(MARKER_RADIUS, labelHeight / 2)
    const marker = { left: MARKER_RADIUS, right: LABEL_OFFSET + labelWidth, top: half, bottom: half }

    const key = JSON.stringify([origin.width, origin.height, rects, marker, points])
    if (key === signature.current) return
    signature.current = key
    const next = fitMapView({ width: origin.width, height: origin.height, points, marker, obstacles: rects })
    setView((v) => (v.scale === next.scale && v.x === next.x && v.y === next.y ? v : next))
  }, [version, points])

  return { view, refFor }
}
