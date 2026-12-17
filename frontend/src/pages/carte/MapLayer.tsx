import { useEffect, useLayoutEffect, useRef, type KeyboardEvent, type PointerEvent, type ReactNode } from 'react'
import { CITY_LABELS, MAP_HEIGHT, MAP_WIDTH, project } from '../../config/stationDisplay'
import { clampPan, toScreen, type MapView, type Pan } from './mapView'
import './MapLayer.css'

const CITIES = CITY_LABELS.map((city) => ({ ...city, point: project(city.lon, city.lat) }))

/** A press that moves less than this is a click, not a drag. */
const DRAG_THRESHOLD = 4
const KEY_STEP = 60
const WHEEL_SETTLE_MS = 150

const KEY_MOVES: Record<string, Pan> = {
  ArrowLeft: { x: KEY_STEP, y: 0 },
  ArrowRight: { x: -KEY_STEP, y: 0 },
  ArrowUp: { x: 0, y: KEY_STEP },
  ArrowDown: { x: 0, y: -KEY_STEP },
}

interface MapLayerProps {
  view: MapView
  pan: Pan
  onPan: (pan: Pan) => void
  children: ReactNode
}

/**
 * The drawing is scaled and moved as a whole; city lettering and markers follow its points
 * but keep their own size, so text stays readable when the map is zoomed out.
 * Dragging, the wheel or the arrow keys move everything together; while moving, the offset is
 * applied directly to the DOM and only handed to `onPan` once the gesture ends.
 */
export function MapLayer({ view, pan, onPan, children }: MapLayerProps) {
  const root = useRef<HTMLDivElement>(null)
  const content = useRef<HTMLDivElement>(null)
  const live = useRef(pan)
  const latest = useRef({ view, onPan })
  const drag = useRef<{ id: number; x: number; y: number; from: Pan; moved: boolean } | null>(null)
  const wheelTimer = useRef<number | undefined>(undefined)

  const apply = (next: Pan): Pan => {
    const box = root.current
    const clamped = box ? clampPan(next, latest.current.view, box.clientWidth, box.clientHeight) : next
    live.current = clamped
    if (content.current) content.current.style.transform = `translate(${clamped.x}px, ${clamped.y}px)`
    return clamped
  }

  useLayoutEffect(() => {
    latest.current = { view, onPan }
  })

  // only a new offset or a new fit moves the map: other renders (live data) must not undo a gesture in progress
  useLayoutEffect(() => {
    if (!drag.current?.moved) apply(pan)
  }, [pan, view])

  useEffect(() => {
    const box = root.current
    if (!box) return
    const onWheel = (event: WheelEvent) => {
      event.preventDefault()
      const unit = event.deltaMode === 1 ? 16 : 1
      const sideways = event.shiftKey && event.deltaX === 0
      const dx = (sideways ? event.deltaY : event.deltaX) * unit
      const dy = (sideways ? 0 : event.deltaY) * unit
      const next = apply({ x: live.current.x - dx, y: live.current.y - dy })
      window.clearTimeout(wheelTimer.current)
      wheelTimer.current = window.setTimeout(() => latest.current.onPan(next), WHEEL_SETTLE_MS)
    }
    box.addEventListener('wheel', onWheel, { passive: false })
    return () => {
      box.removeEventListener('wheel', onWheel)
      window.clearTimeout(wheelTimer.current)
    }
  }, [])

  const onPointerDown = (event: PointerEvent<HTMLDivElement>) => {
    if (event.button !== 0 || (event.target as Element).closest('button')) return
    drag.current = { id: event.pointerId, x: event.clientX, y: event.clientY, from: live.current, moved: false }
  }

  const onPointerMove = (event: PointerEvent<HTMLDivElement>) => {
    const current = drag.current
    if (!current || current.id !== event.pointerId) return
    const dx = event.clientX - current.x
    const dy = event.clientY - current.y
    if (!current.moved) {
      if (Math.hypot(dx, dy) < DRAG_THRESHOLD) return
      current.moved = true
      event.currentTarget.setPointerCapture(event.pointerId)
      event.currentTarget.classList.add('is-dragging')
    }
    apply({ x: current.from.x + dx, y: current.from.y + dy })
  }

  const onPointerEnd = (event: PointerEvent<HTMLDivElement>) => {
    const current = drag.current
    if (!current || current.id !== event.pointerId) return
    drag.current = null
    event.currentTarget.classList.remove('is-dragging')
    if (current.moved) onPan(live.current)
  }

  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    const move = KEY_MOVES[event.key]
    if (!move || event.target !== event.currentTarget) return
    event.preventDefault()
    onPan(apply({ x: live.current.x + move.x, y: live.current.y + move.y }))
  }

  return (
    <div
      ref={root}
      className="map-layer"
      tabIndex={0}
      role="region"
      aria-label="Carte des stations, flèches pour la déplacer"
      onPointerDown={onPointerDown}
      onPointerMove={onPointerMove}
      onPointerUp={onPointerEnd}
      onPointerCancel={onPointerEnd}
      onKeyDown={onKeyDown}
    >
      <div ref={content} className="map-layer__content">
        <img
          className="map-layer__image"
          src="/maps/europe-centrale.svg"
          width={MAP_WIDTH}
          height={MAP_HEIGHT}
          style={{ transform: `translate(${view.x}px, ${view.y}px) scale(${view.scale})` }}
          alt=""
          draggable={false}
        />
        {CITIES.map(({ name, point }) => {
          const [x, y] = toScreen(view, point)
          return (
            <span key={name} className="map-layer__city" style={{ left: x + 8, top: y }} aria-hidden>
              {name}
            </span>
          )
        })}
        {children}
      </div>
    </div>
  )
}
