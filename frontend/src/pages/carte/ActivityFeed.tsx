import type { ActivityEvent } from '../../api/types'
import { formatTime } from '../../lib/format'
import { useTechView } from '../../ui'
import { plainRow, technicalDetail } from './activityText'
import './ActivityFeed.css'

const SHOWN = 4

function preciseTime(value: string): string {
  const date = new Date(value)
  const clock = new Intl.DateTimeFormat('fr-FR', { hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23' }).format(date)
  return `${clock}.${String(date.getMilliseconds()).padStart(3, '0')}`
}

interface ActivityFeedProps {
  events: ActivityEvent[]
  liveIds: ReadonlySet<string>
  stationOf: (event: ActivityEvent) => string
}

export function ActivityFeed({ events, liveIds, stationOf }: ActivityFeedProps) {
  const { enabled: technical } = useTechView()
  const shown = events.slice(0, SHOWN)
  return (
    <section className="activity-feed" aria-label="Activité en direct">
      <h2 className="activity-feed__title">{technical ? 'Kafka · derniers événements' : 'Activité'}</h2>
      <ol className="activity-feed__list">
        {shown.map((event) => {
          const station = stationOf(event)
          const classes = ['activity-feed__row', liveIds.has(event.eventId) && 'is-new', technical && 'is-technical']
          if (technical) {
            return (
              <li key={event.eventId} className={classes.filter(Boolean).join(' ')}>
                <span className="activity-feed__time">{preciseTime(event.occurredAt)}</span>
                <span className={event.type === 'ALERT' ? 'activity-feed__topic is-signal' : 'activity-feed__topic'}>{event.topic}</span>
                <span className="activity-feed__detail">{technicalDetail(event, station)}</span>
              </li>
            )
          }
          const row = plainRow(event, station)
          return (
            <li key={event.eventId} className={classes.filter(Boolean).join(' ')}>
              <span className="activity-feed__time">{formatTime(event.occurredAt)}</span>
              <span className={row.signal ? 'activity-feed__label is-signal' : 'activity-feed__label'}>{row.label}</span>
              <span className="activity-feed__detail">{row.detail}</span>
            </li>
          )
        })}
      </ol>
    </section>
  )
}
