import type { ReactNode } from 'react'
import { CITY_LABELS, MAP_HEIGHT, MAP_WIDTH, project } from '../../config/stationDisplay'
import './MapLayer.css'

const CITIES = CITY_LABELS.map((city) => ({ ...city, point: project(city.lon, city.lat) }))

/** The drawing, city lettering and markers share one fixed 1440 × 900 box so they never drift apart. */
export function MapLayer({ children }: { children: ReactNode }) {
  return (
    <div className="map-layer" style={{ width: MAP_WIDTH, height: MAP_HEIGHT }}>
      <img className="map-layer__image" src="/maps/europe-centrale.svg" width={MAP_WIDTH} height={MAP_HEIGHT} alt="" />
      {CITIES.map(({ name, point: [x, y] }) => (
        <span key={name} className="map-layer__city" style={{ left: x + 8, top: y }} aria-hidden>
          {name}
        </span>
      ))}
      {children}
    </div>
  )
}
