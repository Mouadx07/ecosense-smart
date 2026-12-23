import type { AlertStatus, AlertType, ModelType, Severity } from '../api/types'

export const ALERT_TYPE_LABELS: Record<AlertType, string> = {
  THRESHOLD: 'Seuil',
  EARLY_WARNING: 'Alerte anticipée',
  OUTLIER: 'Anomalie',
  MODEL_DRIFT: 'Dérive de modèle',
}

export const ALERT_STATUS_LABELS: Record<AlertStatus, string> = {
  OPEN: 'À traiter',
  ACKNOWLEDGED: 'Acquittée',
  RESOLVED: 'Résolue',
}

export const SEVERITY_LABELS: Record<Severity, string> = {
  CRITICAL: 'Critique',
  WARNING: 'Avertissement',
  INFO: 'Info',
}

export const MODEL_TYPE_LABELS: Record<ModelType, string> = {
  GRU: 'GRU',
  TRANSFORMER: 'Transformer',
  TRANSFORMER_MT: 'Multitâche',
}

export const ACTIVITY_LABELS: Record<string, string> = {
  OBSERVATION: 'Nouvelle mesure',
  PREDICTION: 'Prévision mise à jour',
  ALERT: 'Alerte',
}

export const ROLE_LABELS: Record<string, string> = {
  VIEWER: 'Lecteur',
  ANALYST: 'Analyste',
  ADMIN: 'Administrateur',
}

const ERROR_MESSAGES: Record<number, string> = {
  400: 'Requête invalide',
  401: 'Session expirée, reconnectez-vous',
  403: "Vous n'avez pas les droits pour cette action",
  404: 'Élément introuvable',
  409: 'Cette alerte a déjà été traitée',
  422: 'Pas assez de mesures récentes pour prévoir',
  503: 'Prévision indisponible pour le moment',
}

export function errorMessage(status: number, path = ''): string {
  if (status === 503 && path.startsWith('/api/alert')) return 'Alertes indisponibles pour le moment'
  return ERROR_MESSAGES[status] ?? 'Une erreur est survenue'
}

function lookup<K extends string>(labels: Record<K, string>, key: string | null | undefined): string {
  if (!key) return '—'
  return (labels as Record<string, string>)[key] ?? key
}

export const alertTypeLabel = (type: string | null | undefined) => lookup(ALERT_TYPE_LABELS, type)
export const alertStatusLabel = (status: string | null | undefined) => lookup(ALERT_STATUS_LABELS, status)
export const severityLabel = (severity: string | null | undefined) => lookup(SEVERITY_LABELS, severity)
export const modelTypeLabel = (type: string | null | undefined) => lookup(MODEL_TYPE_LABELS, type)
