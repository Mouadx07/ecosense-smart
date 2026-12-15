import { useMemo, type ReactNode } from 'react'
import { AuthContext, type AuthState } from './authContext'
import { keycloak, logout } from './keycloak'
import { hasRole, rolesFromToken } from './roles'

export function AuthProvider({ children }: { children: ReactNode }) {
  const value = useMemo<AuthState>(() => {
    const roles = rolesFromToken(keycloak.tokenParsed)
    const username = (keycloak.tokenParsed?.preferred_username as string | undefined) ?? ''
    return { username, roles, hasRole: (role) => hasRole(roles, role), logout }
  }, [])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
