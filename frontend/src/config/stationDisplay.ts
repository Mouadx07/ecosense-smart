import { geoConicConformal, type GeoProjection } from 'd3-geo'

/** Coordinate space of `public/maps/europe-centrale.svg`; markers and labels are placed in the same box. */
export const MAP_WIDTH = 1440
export const MAP_HEIGHT = 900

/** Same projection as the one the map drawing was made with. */
export function mapProjection(): GeoProjection {
  return geoConicConformal().parallels([43, 52]).rotate([-12, 0]).center([0, 47.4]).scale(3500).translate([580, 400])
}

const projection = mapProjection()

export function project(lon: number, lat: number): [number, number] {
  const point = projection([lon, lat])
  if (!point) throw new Error(`cannot project ${lon}, ${lat}`)
  return point
}

export type Dataset = 'UCI_AIR_QUALITY' | 'JENA_CLIMATE'

export interface StationDisplay {
  lon: number
  lat: number
  /** The dataset does not name the place: drawn at a plausible spot and labelled as such. */
  approximate: boolean
  /** Used only when the sensors API does not say which dataset a station replays. */
  dataset: Dataset
}

export const STATION_DISPLAY: Record<string, StationDisplay> = {
  'JENA-01': { lon: 11.5892, lat: 50.9271, approximate: false, dataset: 'JENA_CLIMATE' },
  'AIRQ-01': { lon: 11.3, lat: 44.5, approximate: true, dataset: 'UCI_AIR_QUALITY' },
}

export const DATASET_LABELS: Record<string, string> = {
  UCI_AIR_QUALITY: 'UCI Air Quality',
  JENA_CLIMATE: 'Jena Climate',
}

export interface CityLabel {
  name: string
  lat: number
  lon: number
}

export const CITY_LABELS: CityLabel[] = [
  { name: 'Berlin', lat: 52.52, lon: 13.4 },
  { name: 'Prague', lat: 50.08, lon: 14.42 },
  { name: 'Munich', lat: 48.14, lon: 11.58 },
  { name: 'Vienne', lat: 48.21, lon: 16.37 },
  { name: 'Zurich', lat: 47.37, lon: 8.54 },
  { name: 'Milan', lat: 45.46, lon: 9.19 },
  { name: 'Rome', lat: 41.9, lon: 12.5 },
]

/** How the secondary-forecast note names a main variable (« optimisé pour le CO »). */
export const MAIN_VARIABLE_PHRASES: Record<string, string> = {
  CO: 'le CO',
  T: 'la température',
}

/** Dataset timestamps are replayed as UTC instants; show them on the dataset's own clock. */
export const DATA_TIME_ZONE = 'UTC'

/** How the station select names what a station measures. */
export const DATASET_PHRASES: Record<string, string> = {
  UCI_AIR_QUALITY: "qualité de l'air",
  JENA_CLIMATE: 'climat',
}

/** Short name of a main variable in running text (« CO (variable principale) »). */
export const MAIN_VARIABLE_NAMES: Record<string, string> = {
  CO: 'CO',
  T: 'température',
}

/** Regulatory reference shown next to the statistical threshold, when one exists. */
export const THRESHOLD_NOTES: Record<string, string> = {
  CO: 'limite UE : 10 mg/m³ sur 8 h',
}
