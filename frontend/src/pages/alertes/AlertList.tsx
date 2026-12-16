import type { AlertResponse } from '../../api/types'
import { formatTime } from '../../lib/format'
import { alertStatusLabel } from '../../lib/labels'
import { AlertGlyph } from '../../ui'
import { alertSubtitle, alertTitle, alertValue, groupByDay } from './alertText'
import './AlertList.css'

interface AlertListProps {
  alerts: AlertResponse[]
  selectedId: string | undefined
  onSelect: (id: string) => void
  sensorCode: (sensorId: string | undefined) => string | undefined
  unitOf: (variableCode: string | undefined) => string | null | undefined
  ruleOf: (ruleId: string | undefined) => Parameters<typeof alertSubtitle>[2]
  empty: string
  now: number
}

export function AlertList({ alerts, selectedId, onSelect, sensorCode, unitOf, ruleOf, empty, now }: AlertListProps) {
  if (!alerts.length) return <p className="alert-list__empty">{empty}</p>
  return (
    <div className="alert-list">
      {groupByDay(alerts, now).map((group) => (
        <section key={group.label} aria-label={group.label}>
          <h3 className="alert-list__day">{group.label}</h3>
          {group.alerts.map((alert) => {
            const open = alert.status === 'OPEN'
            const classes = [
              'alert-row',
              alert.id === selectedId && 'alert-row--selected',
              alert.status === 'RESOLVED' && 'alert-row--resolved',
            ]
            return (
              <button
                key={alert.id}
                type="button"
                className={classes.filter(Boolean).join(' ')}
                aria-current={alert.id === selectedId ? 'true' : undefined}
                onClick={() => onSelect(alert.id)}
              >
                <AlertGlyph type={alert.type ?? ''} />
                <span className="alert-row__text">
                  <span className="alert-row__title">{alertTitle(alert)}</span>
                  <span className="alert-row__subtitle">
                    {alertSubtitle(alert, sensorCode(alert.sensorId), ruleOf(alert.ruleId))}
                  </span>
                </span>
                <span className={open && alert.type === 'EARLY_WARNING' ? 'alert-row__value is-signal' : 'alert-row__value'}>
                  {alertValue(alert, unitOf(alert.variableCode))}
                </span>
                <span className={open ? 'alert-row__status is-signal' : 'alert-row__status'}>{alertStatusLabel(alert.status)}</span>
                <span className="alert-row__time">{alert.raisedAt ? formatTime(alert.raisedAt) : '—'}</span>
              </button>
            )
          })}
        </section>
      ))}
    </div>
  )
}
