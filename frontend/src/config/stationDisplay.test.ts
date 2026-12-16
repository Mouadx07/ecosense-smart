import { describe, expect, it } from 'vitest'
import { CITY_LABELS, MAP_HEIGHT, MAP_WIDTH, STATION_DISPLAY, project } from './stationDisplay'

function near([x, y]: [number, number], [ex, ey]: [number, number]) {
  expect(x).toBeCloseTo(ex, 0)
  expect(y).toBeCloseTo(ey, 0)
}

describe('map projection', () => {
  it('puts the projection centre on the translate point', () => {
    near(project(12, 47.4), [580, 400])
  })

  it('places the stations and cities where the drawing has them', () => {
    near(project(STATION_DISPLAY['JENA-01'].lon, STATION_DISPLAY['JENA-01'].lat), [564.2, 185])
    near(project(STATION_DISPLAY['AIRQ-01'].lon, STATION_DISPLAY['AIRQ-01'].lat), [549.6, 576.6])
    near(project(13.4, 52.52), [632.1, 87.3])
    near(project(11.58, 48.14), [562.9, 354.9])
  })

  it('keeps every label inside the map box', () => {
    for (const city of CITY_LABELS) {
      const [x, y] = project(city.lon, city.lat)
      expect(x).toBeGreaterThan(0)
      expect(x).toBeLessThan(MAP_WIDTH)
      expect(y).toBeGreaterThan(0)
      expect(y).toBeLessThan(MAP_HEIGHT)
    }
  })

  it('marks the Air Quality station as approximate only', () => {
    expect(STATION_DISPLAY['AIRQ-01'].approximate).toBe(true)
    expect(STATION_DISPLAY['JENA-01'].approximate).toBe(false)
  })
})
