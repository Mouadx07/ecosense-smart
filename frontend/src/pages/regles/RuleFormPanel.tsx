import { useState, type FormEvent } from 'react'
import type { AlertRuleResponse, AlertType, SensorDto, Severity, VariableDto } from '../../api/types'
import { formatUnit } from '../../lib/format'
import { ALERT_TYPE_LABELS, SEVERITY_LABELS } from '../../lib/labels'
import { Button, Field, Panel, Toggle } from '../../ui'
import { sensorOption } from '../carte/model'
import {
  EMPTY_RULE,
  HORIZONS,
  OPERATOR_LABELS,
  RULE_TYPES,
  SEVERITIES,
  SOURCE_LABELS,
  formFromRule,
  toRequest,
  usesHorizon,
  validateRule,
  type RuleErrors,
  type RuleForm,
  type RuleOperator,
  type RuleSource,
} from './ruleForm'
import { useSaveRule } from './useReglesData'
import './RuleFormPanel.css'

const TYPE_HINTS: Record<AlertType, string> = {
  THRESHOLD: 'Alerte quand la valeur franchit le seuil.',
  OUTLIER: 'Alerte quand la mesure s’écarte de la prévision à +1 h de plus de k fois l’erreur habituelle (σ).',
  EARLY_WARNING: 'Alerte quand la probabilité de dépasser le seuil dans l’horizon choisi atteint le minimum.',
  MODEL_DRIFT: 'Alerte quand l’erreur glissante du modèle dépasse ce multiple de son erreur de validation.',
}

interface RuleFormPanelProps {
  rule?: AlertRuleResponse
  sensors: SensorDto[]
  variables: VariableDto[]
  onClose: () => void
  onSaved: (rule: AlertRuleResponse) => void
}

export function RuleFormPanel({ rule, sensors, variables, onClose, onSaved }: RuleFormPanelProps) {
  const [form, setForm] = useState<RuleForm>(() => (rule ? formFromRule(rule) : { ...EMPTY_RULE, sensorId: sensors[0]?.id ?? '' }))
  const [errors, setErrors] = useState<RuleErrors>({})
  const save = useSaveRule()

  // The table toggle may flip the rule while its form is open.
  const [seenEnabled, setSeenEnabled] = useState(rule?.enabled)
  if (rule && rule.enabled !== seenEnabled) {
    setSeenEnabled(rule.enabled)
    setForm((previous) => ({ ...previous, enabled: rule.enabled }))
  }

  const sensor = sensors.find((s) => s.id === form.sensorId)
  const variableCodes = sensor?.variableCodes ?? []
  const variableLabel = (code: string) => variables.find((v) => v.code === code)?.label ?? code
  const rawUnit = variables.find((v) => v.code === form.variableCode)?.unit
  const unit = rawUnit ? formatUnit(rawUnit) : undefined

  const set = <K extends keyof RuleForm>(key: K, value: RuleForm[K]) => {
    setForm((previous) => ({ ...previous, [key]: value }))
    setErrors((previous) => ({ ...previous, [key]: undefined }))
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    const found = validateRule(form)
    setErrors(found)
    if (Object.values(found).some(Boolean)) return
    save.mutate({ id: rule?.id, request: toRequest(form) }, { onSuccess: onSaved })
  }

  const describedBy = (key: keyof RuleForm) => (errors[key] ? `rule-${key}-error` : undefined)
  const input = (key: keyof RuleForm, props: { placeholder?: string; mono?: boolean } = {}) => (
    <input
      id={`rule-${key}`}
      className={props.mono === false ? 'input' : 'input input--mono'}
      inputMode={props.mono === false ? undefined : 'decimal'}
      value={form[key] as string}
      placeholder={props.placeholder}
      aria-invalid={errors[key] ? true : undefined}
      aria-describedby={describedBy(key)}
      onChange={(event) => set(key, event.target.value as RuleForm[typeof key])}
    />
  )

  const operatorField = (
    <Field id="rule-operator" label="Condition">
      <select
        id="rule-operator"
        className="input"
        value={form.operator}
        onChange={(event) => set('operator', event.target.value as RuleOperator)}
      >
        {Object.entries(OPERATOR_LABELS).map(([value, label]) => (
          <option key={value} value={value}>
            {label}
          </option>
        ))}
      </select>
    </Field>
  )

  const horizonField = (
    <Field id="rule-horizonHours" label="Horizon" error={errors.horizonHours}>
      <select
        id="rule-horizonHours"
        className="input"
        value={form.horizonHours}
        onChange={(event) => set('horizonHours', event.target.value)}
      >
        {HORIZONS.map((h) => (
          <option key={h} value={String(h)}>
            +{h} h
          </option>
        ))}
      </select>
    </Field>
  )

  return (
    <Panel className="rule-form" role="region" aria-label={rule ? 'Modifier la règle' : 'Nouvelle règle'}>
      <form onSubmit={submit} noValidate>
        <div className="rule-form__head">
          <h2>{rule ? 'Modifier la règle' : 'Nouvelle règle'}</h2>
          <label className="rule-form__enabled">
            <span>Active</span>
            <Toggle label="Règle active" checked={form.enabled} onChange={(value) => set('enabled', value)} />
          </label>
        </div>

        <Field id="rule-name" label="Nom" error={errors.name}>
          {input('name', { mono: false, placeholder: 'ex. CO au-dessus du p90' })}
        </Field>

        <Field id="rule-type" label="Type" hint={TYPE_HINTS[form.type]}>
          <select
            id="rule-type"
            className="input"
            value={form.type}
            onChange={(event) => set('type', event.target.value as AlertType)}
          >
            {RULE_TYPES.map((type) => (
              <option key={type} value={type}>
                {ALERT_TYPE_LABELS[type]}
              </option>
            ))}
          </select>
        </Field>

        <div className="rule-form__row">
          <Field id="rule-sensorId" label="Station" error={errors.sensorId}>
            <select
              id="rule-sensorId"
              className="input"
              value={form.sensorId}
              aria-invalid={errors.sensorId ? true : undefined}
              aria-describedby={describedBy('sensorId')}
              onChange={(event) => {
                set('sensorId', event.target.value)
                set('variableCode', '')
              }}
            >
              <option value="">Choisir…</option>
              {sensors.map((s) => (
                <option key={s.id} value={s.id}>
                  {sensorOption(s)}
                </option>
              ))}
            </select>
          </Field>
          <Field id="rule-variableCode" label="Variable" error={errors.variableCode}>
            <select
              id="rule-variableCode"
              className="input"
              value={form.variableCode}
              aria-invalid={errors.variableCode ? true : undefined}
              aria-describedby={describedBy('variableCode')}
              onChange={(event) => set('variableCode', event.target.value)}
            >
              <option value="">Choisir…</option>
              {variableCodes.map((code) => (
                <option key={code} value={code}>
                  {variableLabel(code).includes(code) ? variableLabel(code) : `${variableLabel(code)} (${code})`}
                </option>
              ))}
            </select>
          </Field>
        </div>

        {form.type === 'THRESHOLD' ? (
          <>
            <div className="rule-form__row">
              <Field id="rule-source" label="Appliquée à">
                <select
                  id="rule-source"
                  className="input"
                  value={form.source}
                  onChange={(event) => set('source', event.target.value as RuleSource)}
                >
                  {Object.entries(SOURCE_LABELS).map(([value, label]) => (
                    <option key={value} value={value}>
                      {label}
                    </option>
                  ))}
                </select>
              </Field>
              {usesHorizon(form) ? horizonField : null}
            </div>
            <div className="rule-form__row">
              {operatorField}
              <Field id="rule-threshold" label={unit ? `Seuil (${unit})` : 'Seuil'} error={errors.threshold}>
                {input('threshold', { placeholder: 'ex. 4,10' })}
              </Field>
            </div>
          </>
        ) : null}

        {form.type === 'OUTLIER' ? (
          <Field id="rule-sigmaFactor" label="Facteur k (× σ)" error={errors.sigmaFactor}>
            {input('sigmaFactor', { placeholder: 'ex. 3' })}
          </Field>
        ) : null}

        {form.type === 'EARLY_WARNING' ? (
          <>
            <div className="rule-form__row">
              <Field id="rule-probabilityMin" label="Probabilité minimale (0 à 1)" error={errors.probabilityMin}>
                {input('probabilityMin', { placeholder: 'ex. 0,35' })}
              </Field>
              {horizonField}
            </div>
            <Field
              id="rule-threshold"
              label={unit ? `Seuil (${unit}), facultatif` : 'Seuil, facultatif'}
              error={errors.threshold}
              hint="Vide : le seuil de la règle « Seuil » de la même variable est utilisé."
            >
              {input('threshold')}
            </Field>
          </>
        ) : null}

        {form.type === 'MODEL_DRIFT' ? (
          <div className="rule-form__row">
            <Field id="rule-driftRatio" label="Ratio RMSE / σ" error={errors.driftRatio}>
              {input('driftRatio', { placeholder: 'ex. 1,5' })}
            </Field>
            <Field id="rule-driftWindowHours" label="Fenêtre glissante (h)" error={errors.driftWindowHours}>
              {input('driftWindowHours', { placeholder: 'ex. 72' })}
            </Field>
          </div>
        ) : null}

        <Field id="rule-severity" label="Gravité">
          <select
            id="rule-severity"
            className="input"
            value={form.severity}
            onChange={(event) => set('severity', event.target.value as Severity)}
          >
            {SEVERITIES.map((s) => (
              <option key={s} value={s}>
                {SEVERITY_LABELS[s]}
              </option>
            ))}
          </select>
        </Field>

        {save.error ? (
          <p className="rule-form__error" role="alert">
            {save.error.message}
          </p>
        ) : null}

        <div className="rule-form__actions">
          <Button variant="primary" type="submit" disabled={save.isPending}>
            {save.isPending ? 'Enregistrement…' : rule ? 'Enregistrer' : 'Créer la règle'}
          </Button>
          <Button onClick={onClose}>Annuler</Button>
        </div>
      </form>
    </Panel>
  )
}
