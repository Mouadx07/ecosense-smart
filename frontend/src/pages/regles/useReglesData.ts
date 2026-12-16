import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../../api/client'
import type { AlertRuleRequest, AlertRuleResponse } from '../../api/types'

const RULES_KEY = ['alert-rules']

function replaceRule(rules: AlertRuleResponse[] | undefined, saved: AlertRuleResponse) {
  if (!rules) return [saved]
  return rules.some((r) => r.id === saved.id) ? rules.map((r) => (r.id === saved.id ? saved : r)) : [...rules, saved]
}

export function useSaveRule() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ id, request }: { id?: string; request: AlertRuleRequest }) =>
      id
        ? api.put<AlertRuleResponse>(`/api/alert-rules/${id}`, request)
        : api.post<AlertRuleResponse>('/api/alert-rules', request),
    onSuccess: (saved) => client.setQueryData<AlertRuleResponse[]>(RULES_KEY, (rules) => replaceRule(rules, saved)),
  })
}

/** The endpoint flips the flag, so the toggle never sends a value. */
export function useToggleRule() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => api.patch<AlertRuleResponse>(`/api/alert-rules/${id}/enabled`),
    onSuccess: (saved) => client.setQueryData<AlertRuleResponse[]>(RULES_KEY, (rules) => replaceRule(rules, saved)),
  })
}
