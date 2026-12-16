import { useEffect, useRef, useState } from 'react'
import { Plus } from 'lucide-react'
import { Segmented, VariableChip } from '../../ui'
import { formatNumber } from '../../lib/format'
import { valueDecimals } from './model'
import './LayerSwitch.css'

const VISIBLE = 5

interface LayerSwitchProps {
  variables: string[]
  mainVariable: string | undefined
  value: string
  onChange: (variable: string) => void
}

export function LayerSwitch({ variables, mainVariable, value, onChange }: LayerSwitchProps) {
  const [open, setOpen] = useState(false)
  const menuRef = useRef<HTMLDivElement>(null)
  const visible = variables.slice(0, VISIBLE)
  const rest = variables.slice(VISIBLE)
  const restSelected = rest.includes(value)

  useEffect(() => {
    if (!open) return
    const close = (event: MouseEvent | KeyboardEvent) => {
      if (event instanceof KeyboardEvent ? event.key === 'Escape' : !menuRef.current?.contains(event.target as Node)) setOpen(false)
    }
    document.addEventListener('mousedown', close)
    document.addEventListener('keydown', close)
    return () => {
      document.removeEventListener('mousedown', close)
      document.removeEventListener('keydown', close)
    }
  }, [open])

  const label = (code: string) => (
    <span className="layer-switch__option">
      {code}
      {code === mainVariable ? <VariableChip /> : null}
    </span>
  )

  return (
    <div className="layer-switch">
      <Segmented
        label="Variable affichée"
        value={restSelected ? '' : value}
        onChange={onChange}
        options={visible.map((code) => ({ value: code, label: label(code) }))}
      />
      {rest.length ? (
        <div className="layer-switch__more" ref={menuRef}>
          <button
            type="button"
            className={restSelected ? 'layer-switch__more-button is-selected' : 'layer-switch__more-button'}
            aria-haspopup="menu"
            aria-expanded={open}
            aria-label="Autres variables"
            onClick={() => setOpen((o) => !o)}
          >
            {restSelected ? label(value) : <Plus size={16} strokeWidth={1.7} aria-hidden />}
          </button>
          {open ? (
            <div className="layer-switch__menu" role="menu">
              {rest.map((code) => (
                <button
                  key={code}
                  type="button"
                  role="menuitemradio"
                  aria-checked={code === value}
                  className="layer-switch__menu-item"
                  onClick={() => {
                    onChange(code)
                    setOpen(false)
                  }}
                >
                  {label(code)}
                </button>
              ))}
            </div>
          ) : null}
        </div>
      ) : null}
    </div>
  )
}

interface LegendProps {
  main: boolean
  unit: string
  threshold?: number
  min?: number
  max?: number
}

/** Colour scale of the shown variable: grey up to the threshold, signal past it; no threshold for a secondary variable. */
export function Legend({ main, unit, threshold, min, max }: LegendProps) {
  if (main && threshold !== undefined) {
    const top = Math.ceil(Math.max(threshold * 1.8, max ?? 0))
    const at = (threshold / top) * 100
    return (
      <div className="map-legend">
        <div className="map-legend__bar">
          <span className="map-legend__scale" style={{ width: `${at}%` }} />
          <span className="map-legend__over" style={{ left: `${at}%` }} />
          <span className="map-legend__tick" style={{ left: `${at}%` }} />
        </div>
        <div className="map-legend__labels">
          <span>0</span>
          <span className="map-legend__threshold" style={{ left: `${at}%` }}>
            seuil {formatNumber(threshold, 2)}
          </span>
          <span>
            {top} {unit}
          </span>
        </div>
      </div>
    )
  }
  return (
    <div className="map-legend">
      <div className="map-legend__bar">
        <span className="map-legend__scale map-legend__scale--flat" style={{ width: '100%' }} />
      </div>
      <div className="map-legend__labels">
        <span>{formatNumber(min, valueDecimals(min))}</span>
        <span>
          {formatNumber(max, valueDecimals(max))} {unit}
        </span>
      </div>
      <p className="map-legend__caption">prévision secondaire · pas de seuil</p>
    </div>
  )
}
