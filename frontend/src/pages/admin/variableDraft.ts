import type { VariableDto } from '../../api/types'
import { parseNumber } from '../regles/ruleForm'

export interface VariableDraft {
  label: string
  unit: string
  minValid: string
  maxValid: string
  missingCode: string
}

const text = (value: number | undefined) => (value === undefined || value === null ? '' : String(value))

export function draftOf(v: VariableDto): VariableDraft {
  return { label: v.label, unit: v.unit, minValid: text(v.minValid), maxValid: text(v.maxValid), missingCode: text(v.missingCode) }
}

/** Validates the draft; returns the variable to send or a French message. An empty bound is cleared. */
export function variableFromDraft(variable: VariableDto, draft: VariableDraft): VariableDto | string {
  if (!draft.label.trim()) return 'Le libellé est obligatoire'
  const numbers: Record<'minValid' | 'maxValid' | 'missingCode', number | undefined> = {
    minValid: undefined,
    maxValid: undefined,
    missingCode: undefined,
  }
  for (const key of ['minValid', 'maxValid', 'missingCode'] as const) {
    if (draft[key].trim() === '') continue
    const value = parseNumber(draft[key])
    if (value === undefined) return 'Les bornes et le code manquant doivent être des nombres'
    numbers[key] = value
  }
  if (numbers.minValid !== undefined && numbers.maxValid !== undefined && numbers.minValid >= numbers.maxValid) {
    return 'Le minimum doit être inférieur au maximum'
  }
  return { ...variable, label: draft.label.trim(), unit: draft.unit.trim(), ...numbers }
}
