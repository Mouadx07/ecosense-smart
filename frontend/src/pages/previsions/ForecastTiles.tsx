import { formatInterval, formatNumber } from '../../lib/format'
import type { ForecastValue } from '../carte/model'
import './ForecastTiles.css'

interface ForecastTilesProps {
  forecast: ForecastValue[]
  unit: string
  decimals: number
  threshold?: number
  probability: number | null | undefined
  tau?: number
}

export function ForecastTiles({ forecast, unit, decimals, threshold, probability, tau }: ForecastTilesProps) {
  const risky = typeof probability === 'number' && tau !== undefined && probability >= tau
  return (
    <section className="forecast-tiles" aria-label="Horizons">
      {[1, 6, 24].map((horizon) => {
        const point = forecast.find((p) => p.horizon === horizon)
        const above = point !== undefined && threshold !== undefined && point.value > threshold
        return (
          <div key={horizon} className={above ? 'forecast-tile forecast-tile--signal' : 'forecast-tile'}>
            <span className="forecast-tile__label">
              Prévu à +{horizon} h{above ? ' · au-dessus du seuil' : ''}
            </span>
            <span className="forecast-tile__value">
              {formatNumber(point?.value, decimals)}
              {unit ? <span className="forecast-tile__unit"> {unit}</span> : null}
            </span>
            <span className="forecast-tile__caption">intervalle {formatInterval(point?.lower, point?.upper, decimals)}</span>
          </div>
        )
      })}
      <div className={risky ? 'forecast-tile forecast-tile--signal' : 'forecast-tile'}>
        <span className="forecast-tile__label">Probabilité de dépassement à +6 h</span>
        <span className="forecast-tile__value">{formatNumber(probability, 2)}</span>
        <span className="forecast-tile__caption forecast-tile__caption--sans">
          calibrée sur la validation{tau !== undefined ? ` · seuil de décision ${formatNumber(tau, 2)}` : ''}
        </span>
      </div>
    </section>
  )
}
