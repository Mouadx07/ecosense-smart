import type { HTMLAttributes } from 'react'
import './Panel.css'

interface PanelProps extends HTMLAttributes<HTMLDivElement> {
  /** Floating over the map: larger radius. */
  floating?: boolean
  /** Holds a forecast rather than a measurement. */
  predicted?: boolean
}

export function Panel({ floating, predicted, className, ...rest }: PanelProps) {
  const classes = ['panel', floating && 'panel--floating', predicted && 'panel--predicted', className]
  return <div className={classes.filter(Boolean).join(' ')} {...rest} />
}
