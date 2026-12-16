import { CENTER, RADIUS, arcPath } from './geometry'
import { formatProbability, formatValue, markerAriaLabel, type MarkerState } from './model'
import './StationMarker.css'

interface StationMarkerProps {
  code: string
  approximate: boolean
  x: number
  y: number
  variable: string
  value: number | null | undefined
  unit: string
  state: MarkerState
  selected: boolean
  onSelect: () => void
}

export function StationMarker({ code, approximate, x, y, variable, value, unit, state, selected, onSelect }: StationMarkerProps) {
  const unmeasured = state.role === 'unmeasured'
  const arc = state.arc !== null ? arcPath(state.arc) : null
  const classes = [
    'station-marker',
    `station-marker--${state.role}`,
    selected && 'station-marker--selected',
    state.risky && 'station-marker--risky',
  ]
  return (
    <button
      type="button"
      className={classes.filter(Boolean).join(' ')}
      style={{ left: x - CENTER, top: y - CENTER }}
      aria-label={markerAriaLabel(code, variable, value, unit, state)}
      aria-pressed={selected}
      onClick={onSelect}
    >
      {state.pulse ? <span className="station-marker__pulse" aria-hidden /> : null}
      <svg className="station-marker__glyph" width={64} height={64} viewBox="0 0 64 64" aria-hidden>
        {selected ? <circle cx={CENTER} cy={CENTER} r={RADIUS + 5} className="station-marker__selection" /> : null}
        <circle cx={CENTER} cy={CENTER} r={RADIUS} className="station-marker__ring" />
        {arc ? <path d={arc} className="station-marker__arc" /> : null}
        <circle
          cx={CENTER}
          cy={CENTER}
          r={unmeasured ? 4.25 : 5}
          className={state.signalDot ? 'station-marker__dot station-marker__dot--signal' : 'station-marker__dot'}
        />
      </svg>
      <span className="station-marker__label" aria-hidden>
        <span className="station-marker__code">
          {code}
          {approximate ? ' · position approximative' : null}
          {unmeasured ? ' · non mesuré' : null}
        </span>
        {unmeasured ? null : (
          <span className="station-marker__value">
            {variable} {typeof value === 'number' ? formatValue(value) : 'manquant'}
            {typeof value === 'number' && unit ? <span className="station-marker__unit"> {unit}</span> : null}
            {state.chip ? <span className="station-marker__chip">p {formatProbability(state.arc)}</span> : null}
          </span>
        )}
      </span>
    </button>
  )
}
