import { describe, expect, it } from 'vitest'
import { EMPTY_RULE, formFromRule, parseNumber, toRequest, validateRule, type RuleForm } from './ruleForm'

const base: RuleForm = { ...EMPTY_RULE, name: 'CO élevé', sensorId: 'a1b2', variableCode: 'CO' }

describe('validateRule', () => {
  it('asks for the common fields in French', () => {
    const errors = validateRule(EMPTY_RULE)
    expect(errors.name).toBe('Donnez un nom à la règle')
    expect(errors.sensorId).toBe('Choisissez une station')
    expect(errors.variableCode).toBe('Choisissez une variable')
    expect(errors.threshold).toBe('Champ obligatoire')
  })

  it('checks the parameters of each type', () => {
    expect(validateRule({ ...base, type: 'OUTLIER', sigmaFactor: '-1' }).sigmaFactor).toBe('Le facteur doit être positif')
    expect(validateRule({ ...base, type: 'EARLY_WARNING', probabilityMin: '1,5' }).probabilityMin).toMatch(/entre 0 et 1/)
    expect(validateRule({ ...base, type: 'MODEL_DRIFT', driftWindowHours: '2.5' }).driftWindowHours).toMatch(/entier/)
    expect(validateRule({ ...base, threshold: 'abc' }).threshold).toBe('Saisissez un nombre')
    expect(validateRule({ ...base, threshold: '4,1' })).toEqual({})
  })
})

describe('toRequest', () => {
  it('sends only the fields of the chosen type', () => {
    const request = toRequest({ ...base, type: 'EARLY_WARNING', probabilityMin: '0,35', threshold: '42' })
    expect(request).toMatchObject({ source: 'PREDICTION', horizonHours: 6, probabilityMin: 0.35 })
    expect(request.sigmaFactor).toBeUndefined()
    expect(request.driftRatio).toBeUndefined()
  })

  it('keeps the source of a threshold rule and drops the horizon for measurements', () => {
    const request = toRequest({ ...base, threshold: '4.1', operator: 'LESS_THAN' })
    expect(request).toMatchObject({ source: 'OBSERVATION', operator: 'LESS_THAN', threshold: 4.1 })
    expect(request.horizonHours).toBeUndefined()
  })

  it('round-trips a drift rule', () => {
    const form = formFromRule({
      id: 'r1',
      name: 'Dérive',
      type: 'MODEL_DRIFT',
      sensorId: 'a1b2',
      variableCode: 'T',
      source: 'OBSERVATION',
      severity: 'INFO',
      enabled: false,
      createdAt: '2026-01-01T00:00:00Z',
      driftRatio: 1.5,
      driftWindowHours: 72,
    })
    expect(toRequest(form)).toMatchObject({ type: 'MODEL_DRIFT', driftRatio: 1.5, driftWindowHours: 72, enabled: false })
  })
})

it('parses French decimals', () => {
  expect(parseNumber(' 0,35 ')).toBe(0.35)
  expect(parseNumber('')).toBeUndefined()
})
