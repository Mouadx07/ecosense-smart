import { describe, expect, it } from 'vitest'
import type { ImportJobResponse } from '../../api/types'
import { importProgress, importStatusText, isRunning } from './importJob'

const job = (patch: Partial<ImportJobResponse>): ImportJobResponse => ({
  id: 'j1',
  fileName: 'air.csv',
  status: 'RUNNING',
  totalRows: 8760,
  acceptedRows: 0,
  flaggedRows: 0,
  ...patch,
})

describe('import job', () => {
  it('measures progress on handled rows', () => {
    expect(importProgress(job({ acceptedRows: 4000, flaggedRows: 380 }))).toBeCloseTo(0.5)
    expect(importProgress(job({ status: 'PENDING', totalRows: 0 }))).toBeUndefined()
    expect(importProgress(job({ status: 'DONE', totalRows: 0 }))).toBe(1)
  })

  it('writes the final state in French', () => {
    expect(importStatusText(job({ status: 'DONE', acceptedRows: 8700, flaggedRows: 60 }))).toBe('Terminé · 8 760 lignes')
    expect(importStatusText(job({ status: 'FAILED' }))).toBe('Échec de l’import')
  })

  it('polls only while the job is open', () => {
    expect(isRunning(job({ status: 'PENDING' }))).toBe(true)
    expect(isRunning(job({ status: 'DONE' }))).toBe(false)
    expect(isRunning(undefined)).toBe(false)
  })
})
