import { DATA_TIME_ZONE } from '../../config/stationDisplay'
import { formatNumber } from '../../lib/format'
import { Panel } from '../../ui'
import { useElementWidth } from '../../ui/useElementWidth'
import { DAY, decimalsFor, emptyRuns, extent, niceTicks, type Bucket, type PeriodSpec } from './quality'
import './TrendDetail.css'

const HEIGHT = 260
const PAD = 8

interface TrendDetailProps {
  label: string
  unit: string
  spec: PeriodSpec
  buckets: Bucket[]
  main: boolean
  loading: boolean
}

const dayParts = new Intl.DateTimeFormat('fr-FR', { weekday: 'short', day: 'numeric', month: 'long', timeZone: DATA_TIME_ZONE })

/** « ven. 5 mars », then « sam. 6 »: the month is written again only when it changes. */
function dayLabels(times: number[]): string[] {
  let month = ''
  return times.map((time) => {
    const parts: Record<string, string> = {}
    for (const p of dayParts.formatToParts(time)) parts[p.type] = p.value
    const label = `${parts.weekday} ${parts.day}${parts.month !== month ? ` ${parts.month}` : ''}`
    month = parts.month
    return label
  })
}

function duration(buckets: number, bucketMs: number): string {
  return bucketMs >= DAY ? `${buckets} j` : `${buckets} h`
}

function segments(buckets: Bucket[], x: (i: number) => number, y: (v: number) => number) {
  const line: string[] = []
  const bands: string[] = []
  let run: number[] = []
  const flush = () => {
    if (run.length === 0) return
    const top = run.map((i) => `${x(i).toFixed(1)},${y(buckets[i].point!.max).toFixed(1)}`)
    const bottom = [...run].reverse().map((i) => `${x(i).toFixed(1)},${y(buckets[i].point!.min).toFixed(1)}`)
    bands.push([...top, ...bottom].join(' '))
    line.push(run.map((i, k) => `${k ? 'L' : 'M'}${x(i).toFixed(1)} ${y(buckets[i].point!.avg).toFixed(1)}`).join(''))
    run = []
  }
  buckets.forEach((b, i) => (b.point ? run.push(i) : flush()))
  flush()
  return { line: line.join(''), bands }
}

export function TrendDetail({ label, unit, spec, buckets, main, loading }: TrendDetailProps) {
  const { ref, width } = useElementWidth<HTMLDivElement>(1000)
  const n = Math.max(buckets.length, 1)
  const cell = width / n
  const x = (i: number) => (i + 0.5) * cell

  const range = extent(buckets)
  const ticks = range ? niceTicks(range[0], range[1]) : []
  const t0 = ticks[0] ?? 0
  const t1 = ticks[ticks.length - 1] ?? 1
  const y = (v: number) => PAD + (1 - (v - t0) / (t1 - t0 || 1)) * (HEIGHT - 2 * PAD)
  const tickDecimals = ticks.length > 1 ? decimalsFor(ticks[1] - ticks[0]) : 0

  const { line, bands } = segments(buckets, x, y)
  const gaps = emptyRuns(buckets)
  const longest = gaps.reduce<(typeof gaps)[number] | null>((a, g) => (!a || g.end - g.first > a.end - a.first ? g : a), null)
  const unitWord = spec.bucketMs >= DAY ? 'ce jour' : 'cette heure'

  const start = buckets[0]?.start ?? 0
  const end = start + n * spec.bucketMs
  const span = end - start || 1
  const days: number[] = []
  for (let d = Math.ceil(start / DAY) * DAY; d < end; d += DAY) days.push(d)
  const dayStarts = [start, ...days.filter((d) => d > start)]
  const labelStep = Math.max(1, Math.ceil(dayStarts.length / 8))
  const shownDays = dayStarts
    .map((d, k) => ({ d, center: (d + (dayStarts[k + 1] ?? end)) / 2, keep: k % labelStep === 0 && (dayStarts[k + 1] ?? end) - d >= 3 * 3_600_000 }))
    .filter((day) => day.keep)
  const labels = dayLabels(shownDays.map((day) => day.d))

  return (
    <Panel className="trend-detail" aria-label="Détail de la variable">
      <div className="trend-detail__head">
        <div className="trend-detail__title">
          <h2>{label}</h2>
          <span className="trend-detail__meta">
            {unit} · {spec.phrase}
            {main ? ' · variable principale des modèles : seuil et alertes' : ''}
          </span>
        </div>
        <span className="trend-detail__legend">
          <span><i className="trend-detail__key trend-detail__key--line" />{spec.bucketMs >= DAY ? 'Moyenne journalière' : 'Moyenne horaire'}</span>
          <span><i className="trend-detail__key trend-detail__key--band" />Min – max</span>
          <span><i className="trend-detail__key trend-detail__key--ring" />Mesures incomplètes</span>
        </span>
      </div>

      <div className="trend-detail__plot">
        <div className="trend-detail__axis" aria-hidden>
          {ticks.map((t) => (
            <span key={t} style={{ top: y(t) }}>
              {formatNumber(t, tickDecimals)}
            </span>
          ))}
        </div>
        <div ref={ref} className="trend-detail__chart">
          <svg width={width} height={HEIGHT} role="img" aria-label={`Évolution : ${label}`}>
            {gaps.map((g) => (
              <rect key={g.first} className="trend-detail__empty" x={g.first * cell} y={0} width={(g.end - g.first) * cell} height={HEIGHT} />
            ))}
            {ticks.map((t) => (
              <line key={t} className="trend-detail__grid" x1={0} x2={width} y1={y(t)} y2={y(t)} />
            ))}
            {days.map((d) => (
              <line key={d} className="trend-detail__day" x1={((d - start) / span) * width} x2={((d - start) / span) * width} y1={0} y2={HEIGHT} />
            ))}
            {bands.map((points, i) => (
              <polygon key={i} className="trend-detail__band" points={points} />
            ))}
            <path className="trend-detail__line" d={line} />
            {buckets.map((b, i) =>
              b.point && b.point.validRatio < 1 ? (
                <circle key={b.start} className="trend-detail__ring" cx={x(i)} cy={y(b.point.avg)} r={3.75}>
                  <title>{`${formatNumber(b.point.validRatio * 100, 0)} % des mesures valides sur ${unitWord}`}</title>
                </circle>
              ) : null,
            )}
          </svg>
          {longest ? (
            <span className="trend-detail__gap-label" style={{ left: longest.first * cell + 4 }}>
              aucune mesure · {duration(longest.end - longest.first, spec.bucketMs)}
            </span>
          ) : null}
          {loading ? <span className="trend-detail__status">Chargement…</span> : null}
          {!loading && !range ? <span className="trend-detail__status">Aucune mesure valide sur la période</span> : null}
        </div>
      </div>

      <div className="trend-detail__ribbon-row">
        <span className="trend-detail__ribbon-label">Données</span>
        <svg className="trend-detail__ribbon" width={width} height={8} aria-label="Complétude des mesures">
          {buckets.map((b, i) => {
            const kind = !b.point ? 'none' : b.point.validRatio < 1 ? 'partial' : 'full'
            const w = Math.max(cell - (cell >= 3 ? 2 : 0.5), 0.5)
            return <rect key={b.start} className={`trend-detail__cell trend-detail__cell--${kind}`} x={i * cell + 0.5} y={0.5} width={w} height={7} />
          })}
        </svg>
      </div>

      <div className="trend-detail__days" aria-hidden>
        {shownDays.map(({ d, center }, k) => (
          <span key={d} style={{ left: `${((center - start) / span) * 100}%` }}>
            {labels[k]}
          </span>
        ))}
      </div>

      <div className="trend-detail__ribbon-legend">
        <span><i className="trend-detail__swatch trend-detail__swatch--full" />{spec.bucketMs >= DAY ? 'Jour complet' : 'Heure complète'}</span>
        <span><i className="trend-detail__swatch trend-detail__swatch--partial" />Partielle</span>
        <span><i className="trend-detail__swatch trend-detail__swatch--none" />Aucune mesure</span>
      </div>
    </Panel>
  )
}
