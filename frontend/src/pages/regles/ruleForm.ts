import type { AlertRuleRequest, AlertRuleResponse, AlertType, Severity } from '../../api/types'
import { formatNumber, formatPercent } from '../../lib/format'

export type RuleSource = 'OBSERVATION' | 'PREDICTION'
export type RuleOperator = 'GREATER_THAN' | 'LESS_THAN'

export const RULE_TYPES: AlertType[] = ['THRESHOLD', 'OUTLIER', 'EARLY_WARNING', 'MODEL_DRIFT']
export const SEVERITIES: Severity[] = ['INFO', 'WARNING', 'CRITICAL']
export const HORIZONS = [1, 6, 24]

export const SOURCE_LABELS: Record<RuleSource, string> = {
  OBSERVATION: 'Mesure',
  PREDICTION: 'Prévision',
}

export const OPERATOR_LABELS: Record<RuleOperator, string> = {
  GREATER_THAN: 'Supérieur à',
  LESS_THAN: 'Inférieur à',
}

/** Form state: numbers stay as typed text until validation. */
export interface RuleForm {
  name: string
  type: AlertType
  sensorId: string
  variableCode: string
  source: RuleSource
  horizonHours: string
  operator: RuleOperator
  threshold: string
  sigmaFactor: string
  probabilityMin: string
  driftRatio: string
  driftWindowHours: string
  severity: Severity
  enabled: boolean
}

export type RuleErrors = Partial<Record<keyof RuleForm, string>>

export const EMPTY_RULE: RuleForm = {
  name: '',
  type: 'THRESHOLD',
  sensorId: '',
  variableCode: '',
  source: 'OBSERVATION',
  horizonHours: '6',
  operator: 'GREATER_THAN',
  threshold: '',
  sigmaFactor: '3',
  probabilityMin: '',
  driftRatio: '1.5',
  driftWindowHours: '72',
  severity: 'WARNING',
  enabled: true,
}

/** Only THRESHOLD lets the user choose; the other types read one kind of event. */
export function sourceOf(form: RuleForm): RuleSource {
  if (form.type === 'THRESHOLD') return form.source
  return form.type === 'EARLY_WARNING' ? 'PREDICTION' : 'OBSERVATION'
}

export function usesHorizon(form: RuleForm): boolean {
  return form.type === 'EARLY_WARNING' || (form.type === 'THRESHOLD' && form.source === 'PREDICTION')
}

const text = (value: number | null | undefined) => (value === null || value === undefined ? '' : String(value))

/** The API does not return operator and horizon: the form falls back to « supérieur à » and +6 h. */
export function formFromRule(rule: AlertRuleResponse): RuleForm {
  const type = (RULE_TYPES as string[]).includes(rule.type) ? (rule.type as AlertType) : 'THRESHOLD'
  return {
    ...EMPTY_RULE,
    name: rule.name,
    type,
    sensorId: rule.sensorId,
    variableCode: rule.variableCode,
    source: rule.source === 'PREDICTION' ? 'PREDICTION' : 'OBSERVATION',
    threshold: text(rule.threshold),
    sigmaFactor: text(rule.sigmaFactor) || EMPTY_RULE.sigmaFactor,
    probabilityMin: text(rule.probabilityMin),
    driftRatio: text(rule.driftRatio) || EMPTY_RULE.driftRatio,
    driftWindowHours: text(rule.driftWindowHours) || EMPTY_RULE.driftWindowHours,
    severity: (SEVERITIES as string[]).includes(rule.severity) ? (rule.severity as Severity) : 'WARNING',
    enabled: rule.enabled,
  }
}

/** Accepts a French decimal comma. */
export function parseNumber(value: string): number | undefined {
  const trimmed = value.trim().replace(',', '.')
  if (trimmed === '') return undefined
  const parsed = Number(trimmed)
  return Number.isFinite(parsed) ? parsed : undefined
}

export function validateRule(form: RuleForm): RuleErrors {
  const errors: RuleErrors = {}
  const number = (key: keyof RuleForm, required: boolean, check?: (n: number) => string | undefined) => {
    const raw = form[key] as string
    if (raw.trim() === '') {
      if (required) errors[key] = 'Champ obligatoire'
      return
    }
    const value = parseNumber(raw)
    if (value === undefined) {
      errors[key] = 'Saisissez un nombre'
      return
    }
    const message = check?.(value)
    if (message) errors[key] = message
  }

  if (!form.name.trim()) errors.name = 'Donnez un nom à la règle'
  else if (form.name.trim().length > 120) errors.name = 'Nom trop long (120 caractères au plus)'
  if (!form.sensorId) errors.sensorId = 'Choisissez une station'
  if (!form.variableCode) errors.variableCode = 'Choisissez une variable'
  if (usesHorizon(form) && !HORIZONS.includes(Number(form.horizonHours))) {
    errors.horizonHours = 'Horizon de 1, 6 ou 24 h'
  }

  switch (form.type) {
    case 'THRESHOLD':
      number('threshold', true)
      break
    case 'OUTLIER':
      number('sigmaFactor', true, (k) => (k > 0 ? undefined : 'Le facteur doit être positif'))
      break
    case 'EARLY_WARNING':
      number('probabilityMin', true, (p) => (p > 0 && p <= 1 ? undefined : 'Probabilité entre 0 et 1 (ex. 0,35)'))
      number('threshold', false)
      break
    case 'MODEL_DRIFT':
      number('driftRatio', true, (r) => (r > 0 ? undefined : 'Le ratio doit être positif'))
      number('driftWindowHours', true, (h) =>
        Number.isInteger(h) && h >= 1 && h <= 720 ? undefined : 'Nombre entier d’heures entre 1 et 720',
      )
      break
  }
  return errors
}

/** Sends only the parameters of the chosen type. */
export function toRequest(form: RuleForm): AlertRuleRequest {
  const request: AlertRuleRequest = {
    name: form.name.trim(),
    type: form.type,
    sensorId: form.sensorId,
    variableCode: form.variableCode,
    source: sourceOf(form),
    severity: form.severity,
    enabled: form.enabled,
  }
  if (usesHorizon(form)) request.horizonHours = Number(form.horizonHours)
  switch (form.type) {
    case 'THRESHOLD':
      request.operator = form.operator
      request.threshold = parseNumber(form.threshold)
      break
    case 'OUTLIER':
      request.sigmaFactor = parseNumber(form.sigmaFactor)
      break
    case 'EARLY_WARNING':
      request.probabilityMin = parseNumber(form.probabilityMin)
      request.threshold = parseNumber(form.threshold)
      if (request.threshold !== undefined) request.operator = form.operator
      break
    case 'MODEL_DRIFT':
      request.driftRatio = parseNumber(form.driftRatio)
      request.driftWindowHours = parseNumber(form.driftWindowHours)
      break
  }
  return request
}

/** One-line summary for the « Paramètres » column. */
export function ruleParameters(rule: AlertRuleResponse, unit?: string): string {
  const suffix = unit ? ` ${unit}` : ''
  switch (rule.type) {
    case 'THRESHOLD':
      return `Seuil ${formatNumber(rule.threshold)}${suffix} · ${rule.source === 'PREDICTION' ? 'prévision' : 'mesure'}`
    case 'OUTLIER':
      return `|écart| > ${formatNumber(rule.sigmaFactor, 1)} σ`
    case 'EARLY_WARNING': {
      const base = `P ≥ ${formatPercent(rule.probabilityMin)}`
      return rule.threshold !== undefined && rule.threshold !== null
        ? `${base} · seuil ${formatNumber(rule.threshold)}${suffix}`
        : base
    }
    case 'MODEL_DRIFT':
      return `RMSE / σ > ${formatNumber(rule.driftRatio, 1)} sur ${rule.driftWindowHours ?? '—'} h`
    default:
      return '—'
  }
}
