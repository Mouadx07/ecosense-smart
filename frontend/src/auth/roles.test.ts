import { describe, expect, it } from 'vitest'
import { hasRole, rolesFromToken } from './roles'

describe('hasRole', () => {
  it('follows VIEWER < ANALYST < ADMIN', () => {
    expect(hasRole(['ADMIN'], 'VIEWER')).toBe(true)
    expect(hasRole(['ADMIN'], 'ANALYST')).toBe(true)
    expect(hasRole(['ADMIN'], 'ADMIN')).toBe(true)
    expect(hasRole(['ANALYST'], 'VIEWER')).toBe(true)
    expect(hasRole(['ANALYST'], 'ANALYST')).toBe(true)
    expect(hasRole(['ANALYST'], 'ADMIN')).toBe(false)
    expect(hasRole(['VIEWER'], 'ANALYST')).toBe(false)
    expect(hasRole(['VIEWER'], 'ADMIN')).toBe(false)
  })

  it('ignores Keycloak default roles', () => {
    expect(hasRole(['offline_access', 'uma_authorization', 'default-roles-ecosense'], 'VIEWER')).toBe(false)
  })

  it('matches technical roles exactly', () => {
    expect(hasRole(['ADMIN'], 'SENSOR')).toBe(false)
    expect(hasRole(['SENSOR'], 'SENSOR')).toBe(true)
    expect(hasRole(['SERVICE'], 'VIEWER')).toBe(false)
  })

  it('reads realm roles from the token', () => {
    expect(rolesFromToken({ realm_access: { roles: ['VIEWER'] } })).toEqual(['VIEWER'])
    expect(rolesFromToken(undefined)).toEqual([])
  })
})
