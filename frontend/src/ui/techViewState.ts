import { createContext, useContext } from 'react'

export const TECH_VIEW_STORAGE_KEY = 'ecosense.techView'

/** The technical view is an ADMIN feature: whatever was stored, it stays off for anyone else. */
export function resolveTechView(stored: string | null, isAdmin: boolean): boolean {
  return isAdmin && stored === 'true'
}

export function readStoredTechView(): string | null {
  try {
    return globalThis.localStorage?.getItem(TECH_VIEW_STORAGE_KEY) ?? null
  } catch {
    return null
  }
}

export function storeTechView(enabled: boolean): void {
  try {
    globalThis.localStorage?.setItem(TECH_VIEW_STORAGE_KEY, String(enabled))
  } catch {
    // storage unavailable (private mode): the choice only lasts for the session
  }
}

export interface TechViewState {
  /** Show ids, codes, latencies and topics. Always false for non-ADMIN users. */
  enabled: boolean
  available: boolean
  setEnabled: (enabled: boolean) => void
}

export const TechViewContext = createContext<TechViewState>({ enabled: false, available: false, setEnabled: () => {} })

export function useTechView(): TechViewState {
  return useContext(TechViewContext)
}
