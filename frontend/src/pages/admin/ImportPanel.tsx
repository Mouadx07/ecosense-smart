import { useRef, useState, type FormEvent } from 'react'
import type { ImportJobResponse, SensorDto } from '../../api/types'
import { formatNumber } from '../../lib/format'
import { Button, Field, Panel } from '../../ui'
import { sensorOption } from '../carte/model'
import { importProgress, importStatusText, isRunning } from './importJob'
import { useImportJob, useStartImport } from './useAdminData'

export function ImportPanel({ sensors, technical }: { sensors: SensorDto[]; technical: boolean }) {
  const fileInput = useRef<HTMLInputElement>(null)
  const [file, setFile] = useState<File>()
  const [sensorCode, setSensorCode] = useState('')
  const [error, setError] = useState<string>()
  const [started, setStarted] = useState<ImportJobResponse>()
  const start = useStartImport()
  const jobQuery = useImportJob(started?.id, started)
  const job = jobQuery.data
  const code = sensorCode || sensors[0]?.code || ''

  const submit = (event: FormEvent) => {
    event.preventDefault()
    if (!code) return setError('Choisissez une station')
    if (!file) return setError('Choisissez un fichier CSV')
    if (!file.name.toLowerCase().endsWith('.csv')) return setError('Le fichier doit être au format CSV')
    setError(undefined)
    start.mutate(
      { file, sensorCode: code },
      {
        onSuccess: (created) => {
          setStarted(created)
          setFile(undefined)
          if (fileInput.current) fileInput.current.value = ''
        },
      },
    )
  }

  const progress = job ? importProgress(job) : undefined
  const failed = job?.status === 'FAILED'
  const message = error ?? start.error?.message

  return (
    <section className="admin__section" aria-labelledby="admin-import">
      <h2 id="admin-import">Import de mesures (CSV)</h2>
      <Panel className="admin__import">
        <form className="admin__import-form" onSubmit={submit} noValidate>
          <Field id="import-sensor" label="Station">
            <select id="import-sensor" className="input" value={code} onChange={(e) => setSensorCode(e.target.value)}>
              {sensors.map((s) => (
                <option key={s.code} value={s.code}>
                  {sensorOption(s)}
                </option>
              ))}
            </select>
          </Field>
          <Field id="import-file" label="Fichier" error={message}>
            <input
              ref={fileInput}
              id="import-file"
              type="file"
              accept=".csv,text/csv"
              className="input admin__file"
              aria-invalid={message ? true : undefined}
              aria-describedby={message ? 'import-file-error' : undefined}
              onChange={(e) => {
                setFile(e.target.files?.[0])
                setError(undefined)
              }}
            />
          </Field>
          <Button variant="primary" type="submit" disabled={start.isPending || isRunning(job)}>
            {start.isPending ? 'Envoi…' : 'Importer'}
          </Button>
        </form>

        {job ? (
          <div className="admin__job" role="status" aria-live="polite">
            <div className="admin__job-head">
              <span className="admin__job-file">{job.fileName}</span>
              <span className={failed ? 'admin__job-state admin__job-state--failed' : 'admin__job-state'}>
                {importStatusText(job)}
              </span>
            </div>
            <div
              className="admin__progress"
              role="progressbar"
              aria-label="Avancement de l'import"
              aria-valuemin={0}
              aria-valuemax={100}
              aria-valuenow={progress === undefined ? undefined : Math.round(progress * 100)}
            >
              <span
                className={progress === undefined && !failed ? 'admin__progress-fill admin__progress-fill--unknown' : 'admin__progress-fill'}
                style={{ width: progress === undefined ? undefined : `${progress * 100}%` }}
              />
            </div>
            <p className="admin__job-caption">
              {formatNumber(job.acceptedRows, 0)} acceptées · {formatNumber(job.flaggedRows, 0)} signalées
              {technical ? ` · job ${job.id}` : ''}
            </p>
            {jobQuery.error ? <p className="admin__error">{jobQuery.error.message}</p> : null}
          </div>
        ) : null}
      </Panel>
    </section>
  )
}
