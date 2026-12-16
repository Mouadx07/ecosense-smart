import { expect, it } from 'vitest'
import type { VariableDto } from '../../api/types'
import { draftOf, variableFromDraft } from './variableDraft'

const co: VariableDto = { id: 'v1', code: 'CO', label: 'Monoxyde de carbone', unit: 'mg/m³', minValid: 0, maxValid: 50, missingCode: -200 }

it('sends edited bounds and clears empty ones', () => {
  const result = variableFromDraft(co, { ...draftOf(co), maxValid: '60,5', missingCode: '' })
  expect(result).toMatchObject({ maxValid: 60.5, minValid: 0 })
  expect((result as VariableDto).missingCode).toBeUndefined()
})

it('rejects inverted or non-numeric bounds in French', () => {
  expect(variableFromDraft(co, { ...draftOf(co), minValid: '80' })).toBe('Le minimum doit être inférieur au maximum')
  expect(variableFromDraft(co, { ...draftOf(co), maxValid: 'abc' })).toMatch(/nombres/)
  expect(variableFromDraft(co, { ...draftOf(co), label: ' ' })).toBe('Le libellé est obligatoire')
})
