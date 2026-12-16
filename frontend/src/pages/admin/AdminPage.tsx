import { useMemo } from 'react'
import { PageHeader, TechSwitch, useTechView } from '../../ui'
import { useSensors, useVariables } from '../carte/useCarteData'
import { ImportPanel } from './ImportPanel'
import { SensorsTable } from './SensorsTable'
import { VariablesTable } from './VariablesTable'
import './AdminPage.css'

export function AdminPage() {
  const { enabled: technical } = useTechView()
  const sensorsQuery = useSensors()
  const variablesQuery = useVariables()
  const sensors = useMemo(() => [...(sensorsQuery.data ?? [])].sort((a, b) => a.code.localeCompare(b.code)), [sensorsQuery.data])
  const variables = useMemo(
    () => [...(variablesQuery.data ?? [])].sort((a, b) => a.code.localeCompare(b.code)),
    [variablesQuery.data],
  )
  const loadError = sensorsQuery.error ?? variablesQuery.error

  return (
    <div className="admin">
      <PageHeader
        title="Administration"
        description="Capteurs, plages valides des variables et import de mesures"
        actions={<TechSwitch />}
      />
      {loadError ? <p className="admin__error">{loadError.message}</p> : null}
      <ImportPanel sensors={sensors} technical={technical} />
      <SensorsTable sensors={sensors} technical={technical} />
      <VariablesTable variables={variables} technical={technical} />
    </div>
  )
}
