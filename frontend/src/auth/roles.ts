export type Role = 'VIEWER' | 'ANALYST' | 'ADMIN' | 'SENSOR' | 'SERVICE'

const RANK: Record<string, number> = { VIEWER: 1, ANALYST: 2, ADMIN: 3 }

/** VIEWER < ANALYST < ADMIN; SENSOR and SERVICE are matched exactly. */
export function hasRole(userRoles: readonly string[], required: Role): boolean {
  const requiredRank = RANK[required]
  if (requiredRank === undefined) return userRoles.includes(required)
  return userRoles.some((role) => (RANK[role] ?? 0) >= requiredRank)
}

export function rolesFromToken(token: { realm_access?: { roles?: string[] } } | undefined): string[] {
  return token?.realm_access?.roles ?? []
}
