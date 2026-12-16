import type { KafkaTopicFlow, PlatformOverview } from '../../api/types'
import { GRAFANA_URL, ZIPKIN_URL } from '../../config/env'
import { formatNumber } from '../../lib/format'
import { PageHeader, Panel, Table, type Column } from '../../ui'
import { ArchitectureDiagram } from './ArchitectureDiagram'
import { breakerText, consumersText, formatMs, lossText, rateText, shortTraceId, upCount } from './platform'
import { TraceWaterfall } from './TraceWaterfall'
import { useLatestTrace, usePlatformOverview } from './usePlateformeData'
import './PlateformePage.css'

const KAFKA_COLUMNS: Column<KafkaTopicFlow>[] = [
  {
    key: 'topic',
    header: 'Topic',
    width: '36%',
    render: (t) => (
      <span className={`plateforme__mono${t.topic === 'alert.raised' ? ' plateforme__signal' : ''}`}>{t.topic}</span>
    ),
  },
  { key: 'rate', header: 'Msg/min', numeric: true, width: '16%', render: (t) => rateText(t.messagesPerMinute) },
  { key: 'lag', header: 'Retard', numeric: true, width: '14%', render: (t) => formatNumber(t.lag, 0) },
  { key: 'dlt', header: 'Rejets (DLT)', numeric: true, width: '14%', render: (t) => formatNumber(t.deadLetters, 0) },
  {
    key: 'consumers',
    header: 'Lu par',
    width: '20%',
    render: (t) => <span className="plateforme__mono plateforme__muted">{consumersText(t)}</span>,
  },
]

function ExternalLink({ href, children }: { href: string; children: string }) {
  return (
    <a className="button button--secondary" href={href} target="_blank" rel="noreferrer">
      {children} ↗
    </a>
  )
}

export function PlateformePage() {
  const overviewQuery = usePlatformOverview()
  const traceQuery = useLatestTrace()
  const overview = overviewQuery.data
  const trace = traceQuery.data

  return (
    <div className="plateforme">
      <PageHeader
        title="Plateforme"
        description="Réservé aux administrateurs · état des services, traces et flux"
        actions={
          <>
            <ExternalLink href={GRAFANA_URL}>Grafana</ExternalLink>
            <ExternalLink href={ZIPKIN_URL}>Zipkin</ExternalLink>
          </>
        }
      />

      {overviewQuery.isError && !overview ? (
        <Panel className="plateforme__error">Impossible de lire l'état de la plateforme.</Panel>
      ) : null}

      <Panel className="plateforme__panel">
        <div className="plateforme__head">
          <h2>Architecture en direct</h2>
          {overview ? <ServiceCount overview={overview} /> : null}
        </div>
        <ArchitectureDiagram components={overview?.components ?? []} topics={overview?.kafkaTopics ?? []} />
      </Panel>

      <Panel className="plateforme__panel">
        <div className="plateforme__head">
          <h2>Parcours d'une prévision</h2>
          {trace ? (
            <a
              className="plateforme__caption plateforme__mono"
              href={`${ZIPKIN_URL}/zipkin/traces/${trace.traceId}`}
              target="_blank"
              rel="noreferrer"
            >
              trace {shortTraceId(trace.traceId)} · {trace.spans.length} étapes · {formatMs(trace.durationMs)}
            </a>
          ) : null}
        </div>
        {trace ? (
          <TraceWaterfall trace={trace} />
        ) : (
          <p className="plateforme__empty">
            {traceQuery.isPending ? 'Chargement…' : 'Aucune trace de prévision récente.'}
          </p>
        )}
      </Panel>

      <div className="plateforme__bottom">
        <Panel className="plateforme__kafka">
          <h2>Flux Kafka</h2>
          <Table
            label="Flux Kafka"
            columns={KAFKA_COLUMNS}
            rows={overview?.kafkaTopics ?? []}
            rowKey={(t) => t.topic}
            empty="—"
          />
        </Panel>
        <Panel className="plateforme__resilience">
          <h2>Résilience</h2>
          <dl>
            <div>
              <dt>Disjoncteur ai-inference</dt>
              <dd className={overview?.resilience.aiInferenceBreaker === 'OPEN' ? 'plateforme__signal' : undefined}>
                {overview ? breakerText(overview.resilience.aiInferenceBreaker) : '—'}
              </dd>
            </div>
            <div>
              <dt>Publication après commit</dt>
              <dd>{overview ? lossText(overview.kafkaTopics) : '—'}</dd>
            </div>
            <div>
              <dt>Doublons ignorés</dt>
              <dd>{formatNumber(overview?.resilience.duplicatesIgnored, 0)}</dd>
            </div>
          </dl>
        </Panel>
      </div>
    </div>
  )
}

function ServiceCount({ overview }: { overview: PlatformOverview }) {
  const total = overview.components.length
  const up = upCount(overview.components)
  return (
    <span className={`plateforme__count${up < total ? ' plateforme__count--down' : ''}`}>
      <span className="plateforme__count-dot" aria-hidden="true" />
      {up} composants sur {total} en service
    </span>
  )
}
