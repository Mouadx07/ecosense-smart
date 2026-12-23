import { describe, expect, it } from 'vitest'
import { errorMessage } from './labels'

describe('errorMessage', () => {
  it('names the service that is unavailable', () => {
    expect(errorMessage(503, '/api/alerts')).toBe('Alertes indisponibles pour le moment')
    expect(errorMessage(503, '/api/alerts/42/acknowledge')).toBe('Alertes indisponibles pour le moment')
    expect(errorMessage(503, '/api/alert-rules')).toBe('Alertes indisponibles pour le moment')
    expect(errorMessage(503, '/api/predictions')).toBe('Prévision indisponible pour le moment')
  })

  it('keeps the other messages whatever the path', () => {
    expect(errorMessage(409, '/api/alerts/42/acknowledge')).toBe('Cette alerte a déjà été traitée')
    expect(errorMessage(500, '/api/alerts')).toBe('Une erreur est survenue')
  })
})
