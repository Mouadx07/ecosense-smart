import type { ReactNode } from 'react'
import './StatStrip.css'

export interface StatCell {
  label: ReactNode
  value: ReactNode
  unit?: string
  caption?: ReactNode
  /** Value crosses its limit: label and number in the signal colour. */
  signal?: boolean
}

interface StatStripProps {
  cells: StatCell[]
  /** The cells are forecasts: dashed border. */
  predicted?: boolean
  label?: string
}

export function StatStrip({ cells, predicted, label }: StatStripProps) {
  return (
    <section
      className={predicted ? 'stat-strip stat-strip--predicted' : 'stat-strip'}
      aria-label={label}
      style={{ gridTemplateColumns: `repeat(${cells.length}, minmax(0, 1fr))` }}
    >
      {cells.map((cell, index) => (
        <div key={index} className={cell.signal ? 'stat-strip__cell stat-strip__cell--signal' : 'stat-strip__cell'}>
          <span className="stat-strip__label">{cell.label}</span>
          <span className="stat-strip__value">
            {cell.value}
            {cell.unit ? <span className="stat-strip__unit"> {cell.unit}</span> : null}
          </span>
          {cell.caption ? <span className="stat-strip__caption">{cell.caption}</span> : null}
        </div>
      ))}
    </section>
  )
}
