import type { ReactNode } from 'react'
import { useAuth } from './authContext'
import type { Role } from './roles'
import { ForbiddenPage } from '../pages/ForbiddenPage'

export function RequireRole({ role, children }: { role: Role; children: ReactNode }) {
  const { hasRole } = useAuth()
  return hasRole(role) ? children : <ForbiddenPage />
}
