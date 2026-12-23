import type { CSSProperties } from 'react'
import type { ComponentStatus, KafkaTopicFlow } from '../../api/types'
import { metricText, shortName } from './platform'
import './ArchitectureDiagram.css'

interface Box {
  name: string
  left: number
  top: number
  width: number
  height: number
}

const BOXES: Box[] = [
  { name: 'api-gateway', left: 200, top: 128, width: 160, height: 64 },
  { name: 'observation-service', left: 430, top: 40, width: 240, height: 64 },
  { name: 'prediction-service', left: 430, top: 128, width: 240, height: 64 },
  { name: 'environment-alert-service', left: 430, top: 218, width: 240, height: 64 },
  { name: 'ai-inference', left: 740, top: 128, width: 180, height: 64 },
  { name: 'kafka', left: 740, top: 230, width: 180, height: 64 },
]

const SOCLE = ['keycloak', 'consul', 'config-server']

type Traffic = { component: string } | { topic: string }

interface Edge {
  from: string
  to: string
  d: string
  traffic: Traffic
}

const EDGES: Edge[] = [
  { from: 'browser', to: 'api-gateway', d: 'M140,160 L200,160', traffic: { component: 'api-gateway' } },
  { from: 'api-gateway', to: 'observation-service', d: 'M360,160 C395,160 395,72 430,72', traffic: { component: 'observation-service' } },
  { from: 'api-gateway', to: 'prediction-service', d: 'M360,160 L430,160', traffic: { component: 'prediction-service' } },
  { from: 'api-gateway', to: 'environment-alert-service', d: 'M360,160 C395,160 395,250 430,250', traffic: { component: 'environment-alert-service' } },
  { from: 'prediction-service', to: 'ai-inference', d: 'M670,160 L740,160', traffic: { component: 'ai-inference' } },
  { from: 'observation-service', to: 'kafka', d: 'M670,72 C710,72 700,262 740,262', traffic: { topic: 'observation.ingested' } },
  { from: 'prediction-service', to: 'kafka', d: 'M670,168 C705,168 705,258 740,258', traffic: { topic: 'prediction.created' } },
  { from: 'environment-alert-service', to: 'kafka', d: 'M670,250 L740,254', traffic: { topic: 'alert.raised' } },
]

interface ArchitectureDiagramProps {
  components: ComponentStatus[]
  topics: KafkaTopicFlow[]
}

export function ArchitectureDiagram({ components, topics }: ArchitectureDiagramProps) {
  const byName = new Map(components.map((c) => [c.name, c]))
  const down = (name: string) => name !== 'browser' && byName.get(name)?.status !== 'UP'
  const active = EDGES.filter((edge) => {
    if (down(edge.from) || down(edge.to)) return false
    if ('topic' in edge.traffic) {
      const topic = edge.traffic.topic
      return (topics.find((t) => t.topic === topic)?.messagesPerMinute ?? 0) > 0
    }
    return byName.get(edge.traffic.component)?.trafficLastMinute === true
  })

  return (
    <div className="architecture">
      <div className="architecture__canvas">
        <svg width="1180" height="310" viewBox="0 0 1180 310" aria-hidden="true" className="architecture__edges">
          <g className="architecture__edge">
            {EDGES.map((edge) => (
              <path key={edge.d} d={edge.d} />
            ))}
          </g>
          <g className="architecture__flow">
            {active.map((edge) => (
              <path key={edge.d} d={edge.d} />
            ))}
          </g>
        </svg>
        <div className="architecture__node" style={{ left: 0, top: 130, width: 140, height: 60 }}>
          <span className="architecture__browser">Navigateur</span>
          <span className="architecture__meta">React · flux SSE</span>
        </div>
        {BOXES.map((box) => (
          <Node
            key={box.name}
            component={byName.get(box.name)}
            name={box.name}
            style={{ left: box.left, top: box.top, width: box.width, height: box.height }}
          />
        ))}
        <div className="architecture__socle">
          <span className="architecture__socle-title">Socle</span>
          {SOCLE.map((name) => (
            <Node key={name} component={byName.get(name)} name={name} compact />
          ))}
        </div>
      </div>
    </div>
  )
}

interface NodeProps {
  component: ComponentStatus | undefined
  name: string
  style?: CSSProperties
  compact?: boolean
}

function Node({ component, name, style, compact }: NodeProps) {
  const isDown = component?.status === 'DOWN'
  const metric = component ? metricText(component) : null
  const meta = [`:${component?.port ?? '—'}`, component?.store].filter(Boolean).join(' · ')
  const classes = ['architecture__node', compact && 'architecture__node--compact', isDown && 'architecture__node--down']
  const statusLabel = component?.status === 'UP' ? 'en service' : isDown ? 'hors service' : 'état inconnu'
  return (
    <div className={classes.filter(Boolean).join(' ')} style={style}>
      <span className="architecture__head">
        <span className="architecture__name">{shortName(name)}</span>
        <span
          className={`architecture__dot architecture__dot--${(component?.status ?? 'UNKNOWN').toLowerCase()}`}
          role="img"
          aria-label={statusLabel}
        />
      </span>
      <span className="architecture__meta">{meta}</span>
      {metric ? <span className="architecture__metric">{metric}</span> : null}
    </div>
  )
}
