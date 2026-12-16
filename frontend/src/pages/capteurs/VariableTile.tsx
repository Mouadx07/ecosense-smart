import { formatNumber, formatPercent } from '../../lib/format'
import { VariableChip } from '../../ui'
import { useElementWidth } from '../../ui/useElementWidth'
import type { Bucket } from './quality'
import { valueDecimals } from './quality'
import './VariableTile.css'

const SPARK_HEIGHT = 28

interface VariableTileProps {
  code: string
  label: string
  unit: string
  latest: number | null
  buckets: Bucket[]
  validRatio: number | null
  main: boolean
  selected: boolean
  technical: boolean
  onSelect: () => void
}

/** Average per bucket, one segment per run of filled buckets. */
function sparkPath(buckets: Bucket[], width: number): string {
  const values = buckets.flatMap((b) => (b.point ? [b.point.avg] : []))
  if (values.length === 0 || width <= 0) return ''
  const lo = Math.min(...values)
  const hi = Math.max(...values)
  const span = hi - lo || 1
  const step = buckets.length > 1 ? width / (buckets.length - 1) : 0
  let path = ''
  let open = false
  buckets.forEach((b, i) => {
    if (!b.point) {
      open = false
      return
    }
    const x = (i * step).toFixed(1)
    const y = (SPARK_HEIGHT - 2 - ((b.point.avg - lo) / span) * (SPARK_HEIGHT - 4)).toFixed(1)
    path += `${open ? 'L' : 'M'}${x} ${y}`
    open = true
  })
  return path
}

export function VariableTile(props: VariableTileProps) {
  const { code, label, unit, latest, buckets, validRatio, main, selected, technical, onSelect } = props
  const { ref, width } = useElementWidth<HTMLSpanElement>(260)
  const points = buckets.flatMap((b) => (b.point ? [b.point] : []))
  const min = points.length ? Math.min(...points.map((p) => p.min)) : null
  const max = points.length ? Math.max(...points.map((p) => p.max)) : null
  const decimals = valueDecimals(latest ?? max, unit)
  const caption = `min ${formatNumber(min, decimals)} · max ${formatNumber(max, decimals)} · ${formatPercent(validRatio, 1)} valides`

  return (
    <button
      type="button"
      className={selected ? 'variable-tile variable-tile--selected' : 'variable-tile'}
      aria-pressed={selected}
      onClick={onSelect}
    >
      <span className="variable-tile__head">
        <span className="variable-tile__label">{label}</span>
        {main ? <VariableChip /> : null}
      </span>
      <span className="variable-tile__value">
        <span className="variable-tile__number">{formatNumber(latest, decimals)}</span>
        <span className="variable-tile__unit">{unit}</span>
      </span>
      <span ref={ref} className="variable-tile__spark">
        <svg width={width} height={SPARK_HEIGHT} aria-hidden>
          <path d={sparkPath(buckets, width)} />
        </svg>
      </span>
      <span className="variable-tile__caption">{technical ? `${code} · ${caption}` : caption}</span>
    </button>
  )
}
