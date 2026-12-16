import { useMemo, useState } from 'react'
import type { AlertRuleResponse } from '../../api/types'
import { formatUnit } from '../../lib/format'
import { alertTypeLabel } from '../../lib/labels'
import { AlertGlyph, Button, PageHeader, Table, TechSwitch, Toggle, useTechView, type Column } from '../../ui'
import { useAlertRules } from '../alertes/useAlertesData'
import { useSensors, useVariables } from '../carte/useCarteData'
import { RuleFormPanel } from './RuleFormPanel'
import { ruleParameters } from './ruleForm'
import { useToggleRule } from './useReglesData'
import './ReglesPage.css'

type Editing = { mode: 'new' } | { mode: 'edit'; id: string } | null

export function ReglesPage() {
  const { enabled: technical } = useTechView()
  const rulesQuery = useAlertRules(true)
  const sensorsQuery = useSensors()
  const variablesQuery = useVariables()
  const toggle = useToggleRule()
  const [editing, setEditing] = useState<Editing>(null)

  const sensors = useMemo(() => [...(sensorsQuery.data ?? [])].sort((a, b) => a.code.localeCompare(b.code)), [sensorsQuery.data])
  const variables = useMemo(() => variablesQuery.data ?? [], [variablesQuery.data])
  const rules = useMemo(
    () => [...(rulesQuery.data ?? [])].sort((a, b) => a.name.localeCompare(b.name, 'fr')),
    [rulesQuery.data],
  )
  const editedRule = editing?.mode === 'edit' ? rules.find((r) => r.id === editing.id) : undefined

  const sensorCode = (id: string) => sensors.find((s) => s.id === id)?.code ?? id.slice(0, 8)
  const variable = (code: string) => variables.find((v) => v.code === code)

  const columns: Column<AlertRuleResponse>[] = [
    {
      key: 'name',
      header: 'Nom',
      render: (rule) => (
        <span className="regles__name">
          {rule.name}
          {technical ? <span className="regles__id">{rule.id}</span> : null}
        </span>
      ),
    },
    {
      key: 'type',
      header: 'Type',
      render: (rule) => (
        <span className="regles__type">
          <AlertGlyph type={rule.type} />
          {alertTypeLabel(rule.type)}
        </span>
      ),
    },
    { key: 'sensor', header: 'Capteur', render: (rule) => sensorCode(rule.sensorId) },
    {
      key: 'variable',
      header: 'Variable',
      render: (rule) => variable(rule.variableCode)?.label ?? rule.variableCode,
    },
    {
      key: 'params',
      header: 'Paramètres',
      render: (rule) => <span className="regles__params">{ruleParameters(rule, formatUnit(variable(rule.variableCode)?.unit))}</span>,
    },
    {
      key: 'enabled',
      header: 'Active',
      width: '72px',
      render: (rule) => (
        <Toggle
          label={`${rule.enabled ? 'Désactiver' : 'Activer'} « ${rule.name} »`}
          checked={rule.enabled}
          disabled={toggle.isPending && toggle.variables === rule.id}
          onChange={() => toggle.mutate(rule.id)}
        />
      ),
    },
  ]

  const formKey = editing?.mode === 'edit' ? editing.id : 'new'

  return (
    <div className="regles">
      <PageHeader
        title="Règles d'alerte"
        description="Seuils, probabilités et sensibilité des détections"
        actions={
          <>
            <TechSwitch />
            <Button variant="primary" onClick={() => setEditing({ mode: 'new' })}>
              Nouvelle règle
            </Button>
          </>
        }
      />

      {toggle.error ? (
        <p className="regles__error" role="alert">
          {toggle.error.message}
        </p>
      ) : null}

      <div className="regles__body">
        <div className="regles__table">
          <Table
            label="Règles d'alerte"
            columns={columns}
            rows={rules}
            rowKey={(rule) => rule.id}
            selectedKey={editing?.mode === 'edit' ? editing.id : undefined}
            onRowClick={(rule) => setEditing({ mode: 'edit', id: rule.id })}
            empty={
              rulesQuery.isLoading ? 'Chargement…' : rulesQuery.error ? rulesQuery.error.message : 'Aucune règle pour le moment'
            }
          />
        </div>
        {editing && (editing.mode === 'new' || editedRule) ? (
          <div className="regles__side">
            <RuleFormPanel
              key={formKey}
              rule={editedRule}
              sensors={sensors}
              variables={variables}
              onClose={() => setEditing(null)}
              onSaved={(saved) => setEditing({ mode: 'edit', id: saved.id })}
            />
          </div>
        ) : null}
      </div>
    </div>
  )
}
