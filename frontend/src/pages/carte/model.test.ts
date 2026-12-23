import { describe, expect, it } from 'vitest'
import type { ModelInfo, SensorDto } from '../../api/types'
import { datasetOf, forecastLink, mainVariableOf, markerAriaLabel, markerState, variableRole } from './model'

const airq: SensorDto = {
  id: 'a',
  stationId: 's1',
  code: 'AIRQ-01',
  name: 'Air Quality',
  status: 'ACTIVE',
  variableCodes: ['CO', 'C6H6', 'NOx', 'NO2', 'T', 'RH', 'AH', 'PT08'],
}

const jena: SensorDto = {
  id: 'j',
  stationId: 's2',
  code: 'JENA-01',
  name: 'Jena',
  status: 'ACTIVE',
  variableCodes: ['p', 'T', 'RH', 'VPmax', 'wv', 'rho'],
}

const airqModel: ModelInfo = {
  dataset: 'UCI_AIR_QUALITY',
  modelType: 'GRU',
  version: '3.1.1',
  variables: ['CO(GT)', 'C6H6(GT)', 'NOx(GT)', 'NO2(GT)', 'T', 'RH', 'AH', 'PT08.S1(CO)'],
  windowSize: 24,
  horizons: [1, 6, 24],
  target: 'CO(GT)',
}

const jenaModel: ModelInfo = {
  ...airqModel,
  dataset: 'JENA_CLIMATE',
  variables: ['p (mbar)', 'T (degC)', 'rh (%)', 'VPmax (mbar)', 'wv (m/s)', 'rho (g/m**3)'],
  target: 'T (degC)',
}

describe('forecast link', () => {
  it('opens the station on the displayed model', () => {
    expect(forecastLink('JENA-01', 'TRANSFORMER_MT')).toBe('/previsions?capteur=JENA-01&modele=TRANSFORMER_MT')
  })

  it('leaves the model out when none is displayed', () => {
    expect(forecastLink('AIRQ-01')).toBe('/previsions?capteur=AIRQ-01')
    expect(forecastLink('AIRQ-01', undefined)).toBe('/previsions?capteur=AIRQ-01')
  })
})

describe('main variable', () => {
  it('maps the model target to the sensor variable by position, whatever the names', () => {
    expect(mainVariableOf(airq, airqModel)).toBe('CO')
    expect(mainVariableOf(jena, jenaModel)).toBe('T')
    expect(mainVariableOf(jena, undefined)).toBeUndefined()
  })

  it('classifies a layer variable as main, secondary or not measured', () => {
    expect(variableRole(airq, 'CO', 'CO')).toBe('main')
    expect(variableRole(airq, 'T', 'CO')).toBe('secondary')
    expect(variableRole(jena, 'NO2', 'T')).toBe('unmeasured')
  })
})

describe('datasetOf', () => {
  it('uses the dataset the API gives for the station', () => {
    expect(datasetOf({ ...airq, dataset: 'jena_climate' } as SensorDto)).toBe('JENA_CLIMATE')
  })

  it('falls back to the display table when the API has no dataset', () => {
    expect(datasetOf(airq)).toBe('UCI_AIR_QUALITY')
    expect(datasetOf({ ...airq, code: 'OTHER' })).toBeUndefined()
  })
})

describe('markerState', () => {
  it('main variable above tau: signal arc, chip and dot', () => {
    const state = markerState({ role: 'main', probability: 0.72, tau: 0.43, openAlert: false, openEarlyWarning: false })
    expect(state).toEqual({ role: 'main', arc: 0.72, risky: true, signalDot: true, pulse: false, chip: true })
  })

  it('main variable below tau: neutral arc, no chip, no orange', () => {
    const state = markerState({ role: 'main', probability: 0.12, tau: 0.43, openAlert: false, openEarlyWarning: false })
    expect(state).toEqual({ role: 'main', arc: 0.12, risky: false, signalDot: false, pulse: false, chip: false })
  })

  it('main variable pulses only while an early warning is open', () => {
    expect(markerState({ role: 'main', probability: 0.5, tau: 0.43, openAlert: true, openEarlyWarning: true }).pulse).toBe(true)
    const acknowledged = markerState({ role: 'main', probability: 0.1, tau: 0.43, openAlert: false, openEarlyWarning: false })
    expect(acknowledged.pulse).toBe(false)
    expect(acknowledged.signalDot).toBe(false)
  })

  it('secondary variable: no arc, chip, orange or pulse even with a risk', () => {
    const state = markerState({ role: 'secondary', probability: 0.9, tau: 0.43, openAlert: true, openEarlyWarning: true })
    expect(state).toEqual({ role: 'secondary', arc: null, risky: false, signalDot: false, pulse: false, chip: false })
  })

  it('variable not measured: dimmed marker with nothing else', () => {
    const state = markerState({ role: 'unmeasured', probability: 0.9, tau: 0.43, openAlert: true, openEarlyWarning: true })
    expect(state).toEqual({ role: 'unmeasured', arc: null, risky: false, signalDot: false, pulse: false, chip: false })
  })

  it('no probability yet: no arc and no risk', () => {
    const state = markerState({ role: 'main', probability: null, tau: 0.43, openAlert: false, openEarlyWarning: false })
    expect(state.arc).toBeNull()
    expect(state.risky).toBe(false)
  })
})

describe('markerAriaLabel', () => {
  const risky = markerState({ role: 'main', probability: 0.72, tau: 0.43, openAlert: false, openEarlyWarning: false })

  it('reads code, variable, value and risk in French', () => {
    expect(markerAriaLabel('AIRQ-01', 'CO', 3.62, 'mg/m³', risky)).toBe(
      'AIRQ-01, CO 3,62 mg/m³, dépassement prévu à +6 h, probabilité 0,72',
    )
  })

  it('describes low risk, secondary and unmeasured markers', () => {
    const low = markerState({ role: 'main', probability: 0.12, tau: 0.43, openAlert: false, openEarlyWarning: false })
    expect(markerAriaLabel('AIRQ-01', 'CO', 1.2, 'mg/m³', low)).toBe('AIRQ-01, CO 1,20 mg/m³, risque faible à +6 h, probabilité 0,12')
    const secondary = markerState({ role: 'secondary', openAlert: false, openEarlyWarning: false })
    expect(markerAriaLabel('AIRQ-01', 'T', 13.1, '°C', secondary)).toBe('AIRQ-01, T 13,1 °C, prévision secondaire')
    const unmeasured = markerState({ role: 'unmeasured', openAlert: false, openEarlyWarning: false })
    expect(markerAriaLabel('JENA-01', 'NO2', null, 'µg/m³', unmeasured)).toBe('JENA-01, NO2 non mesuré')
  })
})
