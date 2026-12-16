import { useState } from 'react'
import type { VariableDto } from '../../api/types'
import { formatNumber, formatUnit } from '../../lib/format'
import { Button, Table, type Column } from '../../ui'
import { useSaveVariable } from './useAdminData'
import { draftOf, variableFromDraft, type VariableDraft } from './variableDraft'

export function VariablesTable({ variables, technical }: { variables: VariableDto[]; technical: boolean }) {
  const save = useSaveVariable()
  const [editingId, setEditingId] = useState<string>()
  const [draft, setDraft] = useState<VariableDraft>({ label: '', unit: '', minValid: '', maxValid: '', missingCode: '' })
  const [error, setError] = useState<string>()

  const start = (v: VariableDto) => {
    setEditingId(v.id)
    setDraft(draftOf(v))
    setError(undefined)
    save.reset()
  }

  const submit = (v: VariableDto) => {
    const result = variableFromDraft(v, draft)
    if (typeof result === 'string') return setError(result)
    setError(undefined)
    save.mutate(result, { onSuccess: () => setEditingId(undefined) })
  }

  const editing = (v: VariableDto) => v.id === editingId
  const cell = (v: VariableDto, key: keyof VariableDraft, label: string, shown: string, numeric = false) =>
    editing(v) ? (
      <input
        className={numeric ? 'input input--compact input--mono' : 'input input--compact'}
        inputMode={numeric ? 'decimal' : undefined}
        aria-label={`${label} de ${v.code}`}
        value={draft[key]}
        onChange={(e) => setDraft({ ...draft, [key]: e.target.value })}
      />
    ) : (
      shown
    )

  const columns: Column<VariableDto>[] = [
    {
      key: 'code',
      header: 'Code',
      render: (v) => (
        <span className="admin__code">
          {v.code}
          {technical ? <span className="admin__id">{v.id}</span> : null}
        </span>
      ),
    },
    { key: 'label', header: 'Libellé', render: (v) => cell(v, 'label', 'Libellé', v.label) },
    { key: 'unit', header: 'Unité', render: (v) => cell(v, 'unit', 'Unité', formatUnit(v.unit)) },
    { key: 'min', header: 'Min valide', numeric: true, render: (v) => cell(v, 'minValid', 'Minimum valide', formatNumber(v.minValid), true) },
    { key: 'max', header: 'Max valide', numeric: true, render: (v) => cell(v, 'maxValid', 'Maximum valide', formatNumber(v.maxValid), true) },
    {
      key: 'missing',
      header: 'Code manquant',
      numeric: true,
      render: (v) => cell(v, 'missingCode', 'Code manquant', formatNumber(v.missingCode, 0), true),
    },
    {
      key: 'actions',
      header: <span className="visually-hidden">Actions</span>,
      width: '200px',
      render: (v) =>
        editing(v) ? (
          <span className="admin__actions">
            <Button onClick={() => submit(v)} disabled={save.isPending}>
              {save.isPending ? 'Enregistrement…' : 'Enregistrer'}
            </Button>
            <Button onClick={() => setEditingId(undefined)}>Annuler</Button>
          </span>
        ) : (
          <span className="admin__actions">
            <Button onClick={() => start(v)} disabled={editingId !== undefined}>
              Modifier
            </Button>
          </span>
        ),
    },
  ]

  const message = error ?? save.error?.message
  return (
    <section className="admin__section" aria-labelledby="admin-variables">
      <h2 id="admin-variables">Variables et plages valides</h2>
      <Table label="Variables" columns={columns} rows={variables} rowKey={(v) => v.id ?? v.code} selectedKey={editingId} />
      {message && editingId ? (
        <p className="admin__error" role="alert">
          {message}
        </p>
      ) : null}
    </section>
  )
}
