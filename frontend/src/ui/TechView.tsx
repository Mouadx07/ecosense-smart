import { useCallback, useMemo, useState, type ReactNode } from 'react'
import { readStoredTechView, resolveTechView, storeTechView, TechViewContext } from './techViewState'

export function TechViewProvider({ isAdmin, children }: { isAdmin: boolean; children: ReactNode }) {
  const [stored, setStored] = useState(readStoredTechView)
  const setEnabled = useCallback(
    (enabled: boolean) => {
      if (!isAdmin) return
      storeTechView(enabled)
      setStored(String(enabled))
    },
    [isAdmin],
  )
  const value = useMemo(
    () => ({ enabled: resolveTechView(stored, isAdmin), available: isAdmin, setEnabled }),
    [stored, isAdmin, setEnabled],
  )
  return <TechViewContext.Provider value={value}>{children}</TechViewContext.Provider>
}
