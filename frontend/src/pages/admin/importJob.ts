import type { ImportJobResponse } from '../../api/types'
import { formatNumber } from '../../lib/format'

export function isRunning(job: ImportJobResponse | undefined): boolean {
  return job?.status === 'PENDING' || job?.status === 'RUNNING'
}

/** Share of rows handled, 0 to 1; unknown while the file is still being counted. */
export function importProgress(job: ImportJobResponse): number | undefined {
  if (job.status === 'DONE') return 1
  if (job.totalRows <= 0) return undefined
  return Math.min(1, (job.acceptedRows + job.flaggedRows) / job.totalRows)
}

const rows = (n: number) => `${formatNumber(n, 0)} ${n > 1 ? 'lignes' : 'ligne'}`

export function importStatusText(job: ImportJobResponse): string {
  switch (job.status) {
    case 'PENDING':
      return 'En attente'
    case 'RUNNING':
      return job.totalRows > 0
        ? `En cours · ${formatNumber(job.acceptedRows + job.flaggedRows, 0)} / ${rows(job.totalRows)}`
        : 'En cours'
    case 'DONE':
      return `Terminé · ${rows(job.totalRows)}`
    case 'FAILED':
      return 'Échec de l’import'
  }
}
