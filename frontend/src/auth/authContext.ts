import { createContext, useContext } from 'react'
import type { Role } from './roles'

export interface AuthState {
  username: string
  roles: string[]
  hasRole: (role: Role) => boolean
  logout: () => Promise<void>
}

export const AuthContext = createContext<AuthState | null>(null)

export function useAuth(): AuthState {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used inside AuthProvider')
  return context
}
