import { useState, type ReactNode } from 'react'
import type { AlertType, ModelType } from '../api/types'
import { MODELS, MODEL_ORDER } from '../config/models'
import { formatDateHour, formatInterval, formatMeasured, formatNumber, formatRelative } from '../lib/format'
import { alertTypeLabel } from '../lib/labels'
import { AlertGlyph } from '../ui/AlertGlyph'
import { Button } from '../ui/Button'
import { DotPlot } from '../ui/DotPlot'
import { ForecastChart, type ForecastPoint, type ObservedPoint } from '../ui/ForecastChart'
import { LiveDot } from '../ui/LiveDot'
import { ModelGlyph, ModelName } from '../ui/ModelGlyph'
import { PageHeader } from '../ui/PageHeader'
import { Panel } from '../ui/Panel'
import { Segmented } from '../ui/Segmented'
import { SignalBanner } from '../ui/SignalBanner'
import { StatStrip } from '../ui/StatStrip'
import { Table, type Column } from '../ui/Table'
import { TechSwitch } from '../ui/TechSwitch'
import { useTechView } from '../ui/techViewState'
import { VariableChip } from '../ui/VariableChip'
import './DevUiPage.css'

const HOUR = 3_600_000
const NOW = Date.UTC(2004, 2, 11, 16)

const CO_SAMPLE = [
  1.4, 1.2, 1.3, 1.5, 1.5, 1.8, 2.0, 2.5, 2.7, 2.6, 2.4, 1.9, 1.8, 1.7, 1.7, 1.7, 1.8, 1.8, 1.8, 1.7, 1.8, 1.9, 2.0,
  2.0, 1.9, 1.9, 2.2, 2.2, 2.6, 3.0, 3.4, 3.6, 3.7, 3.2, 2.8, 2.6, 2.6, null, 2.4, 2.4, 2.5, 2.5, 2.6, 2.4, 2.5, 2.7,
  3.1, 3.7, 4.1,
]
const T_SAMPLE = CO_SAMPLE.map((v, i) => (v === null ? null : 11 + Math.sin(i / 4) * 2.5 + v * 0.4))

const observed = (values: (number | null)[]): ObservedPoint[] =>
  values.map((value, i) => ({ time: NOW - (values.length - 1 - i) * HOUR, value }))

const CO_FORECAST: ForecastPoint[] = [
  { horizon: 1, time: NOW + HOUR, value: 3.95, lower: 2.47, upper: 5.43 },
  { horizon: 6, time: NOW + 6 * HOUR, value: 4.6, lower: 2.49, upper: 6.71 },
  { horizon: 24, time: NOW + 24 * HOUR, value: 3.3, lower: 0.85, upper: 5.75 },
]
const T_FORECAST: ForecastPoint[] = [
  { horizon: 1, time: NOW + HOUR, value: 12.4 },
  { horizon: 6, time: NOW + 6 * HOUR, value: 9.8 },
  { horizon: 24, time: NOW + 24 * HOUR, value: 13.6 },
]

interface Row {
  name: string
  unit: string
  measured: number | null
  h1: number
  h6: number
  h24: number
}

const ROWS: Row[] = [
  { name: "Dioxyde d'azote", unit: 'µg/m³', measured: 112, h1: 118, h6: 131, h24: 104 },
  { name: 'Benzène', unit: 'µg/m³', measured: 9.8, h1: 10.6, h6: 13.2, h24: 8.9 },
  { name: "Oxydes d'azote", unit: 'ppb', measured: null, h1: 214, h6: 262, h24: 188 },
  { name: 'Réponse capteur CO', unit: 'brut', measured: 1182, h1: 1205, h6: 1263, h24: 1121 },
]

const COLUMNS: Column<Row>[] = [
  {
    key: 'name',
    header: 'Variable',
    render: (row) => (
      <>
        {row.name} <span className="muted">{row.unit}</span>
      </>
    ),
  },
  { key: 'measured', header: 'Mesuré à 17:00', numeric: true, render: (row) => formatMeasured(row.measured, row.measured !== null && row.measured < 20 ? 1 : 0) },
  { key: 'h1', header: '+1 h', numeric: true, render: (row) => formatNumber(row.h1, row.h1 < 20 ? 1 : 0) },
  { key: 'h6', header: '+6 h', numeric: true, render: (row) => formatNumber(row.h6, row.h6 < 20 ? 1 : 0) },
  { key: 'h24', header: '+24 h', numeric: true, render: (row) => formatNumber(row.h24, row.h24 < 20 ? 1 : 0) },
]

const ALERT_TYPES: AlertType[] = ['THRESHOLD', 'EARLY_WARNING', 'OUTLIER', 'MODEL_DRIFT']
const CO_THRESHOLD = { value: 4.1, label: 'seuil statistique P90 · 4,10 mg/m³ (90 % des valeurs d’entraînement sont en dessous ; limite UE : 10 mg/m³ sur 8 h)' }

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="dev-ui__section">
      <h2>{title}</h2>
      {children}
    </section>
  )
}

export default function DevUiPage() {
  const [model, setModel] = useState<ModelType>('TRANSFORMER_MT')
  const [status, setStatus] = useState('OPEN')
  const [selected, setSelected] = useState<string>(ROWS[1].name)
  const [online, setOnline] = useState(true)
  const [renderedAt] = useState(() => Date.now())
  const { enabled: techView } = useTechView()

  return (
    <div className="dev-ui">
      <PageHeader
        title="Composants"
        description="Référence visuelle des composants partagés, avec des données d'exemple"
        actions={
          <>
            <TechSwitch />
            <Button variant="primary">Relancer la prévision</Button>
          </>
        }
      />

      <Section title="Segmented">
        <div className="dev-ui__row">
          <Segmented<ModelType>
            label="Modèle"
            value={model}
            onChange={setModel}
            options={MODEL_ORDER.map((type) => ({ value: type, label: <ModelName type={type} inherit /> }))}
          />
          <span className="muted dev-ui__caption">
            {MODELS[model].architecture} · fenêtre 48 h · {formatNumber(41585, 0)} paramètres
          </span>
        </div>
        <Segmented
          label="Statut"
          value={status}
          onChange={setStatus}
          options={[
            { value: 'OPEN', label: 'À traiter' },
            { value: 'ACKNOWLEDGED', label: 'Acquittées' },
            { value: 'RESOLVED', label: 'Résolues' },
          ]}
        />
      </Section>

      <Section title="SignalBanner">
        <SignalBanner
          kind="predicted"
          detail="p = 0,72 ≥ seuil de décision 0,43"
          action={<a href="#alertes">Voir l'alerte anticipée →</a>}
        >
          Dépassement <b>prévu</b> dans 6 h
        </SignalBanner>
        <SignalBanner kind="measured" detail="4,32 mg/m³ > 4,10 mg/m³">
          Dépassement <b>mesuré</b> à 17 h
        </SignalBanner>
      </Section>

      <Section title="ForecastChart · variable principale">
        <ForecastChart
          mode="main"
          observed={observed(CO_SAMPLE)}
          forecast={CO_FORECAST}
          now={NOW}
          unit="mg/m³"
          caption="CO en mg/m³ · 48 h mesurées, 24 h prévues"
          threshold={CO_THRESHOLD}
        />
      </Section>

      <Section title="ForecastChart · prévision secondaire">
        <ForecastChart
          mode="secondary"
          observed={observed(T_SAMPLE)}
          forecast={T_FORECAST}
          now={NOW}
          unit="°C"
          decimals={1}
          caption="Température en °C · 48 h mesurées, 24 h prévues"
          note="Prévision secondaire : le modèle est optimisé pour le CO ; pas d'intervalle ni de seuil."
          threshold={CO_THRESHOLD}
        />
      </Section>

      <Section title="StatStrip">
        <StatStrip
          predicted
          label="Horizons"
          cells={CO_FORECAST.map((p) => ({
            label: p.value > CO_THRESHOLD.value ? `Prévu à +${p.horizon} h · au-dessus du seuil` : `Prévu à +${p.horizon} h`,
            value: formatNumber(p.value, 2),
            unit: 'mg/m³',
            caption: `intervalle ${formatInterval(p.lower, p.upper)}`,
            signal: p.value > CO_THRESHOLD.value,
          })).concat({
            label: 'Probabilité de dépassement à +6 h',
            value: formatNumber(0.72, 2),
            unit: '',
            caption: 'calibrée sur la validation · seuil de décision 0,43',
            signal: true,
          })}
        />
        <StatStrip
          label="Mesures"
          cells={[
            { label: 'Dernière mesure', value: formatNumber(4.12, 2), unit: 'mg/m³', caption: formatDateHour(NOW, 'UTC') },
            { label: 'À traiter', value: '3', caption: 'alertes ouvertes' },
            { label: 'Couverture 90 %', value: formatNumber(0.91, 2), caption: 'sur 72 h' },
          ]}
        />
      </Section>

      <Section title="Table">
        <div className="dev-ui__row dev-ui__row--between">
          <span className="dev-ui__caption">
            <VariableChip /> CO · monoxyde de carbone
          </span>
          <span className="muted dev-ui__caption">
            Prévision secondaire · sans intervalle ni seuil · le modèle est optimisé pour le CO
          </span>
        </div>
        <Table
          label="Autres variables prévues"
          columns={COLUMNS}
          rows={ROWS}
          rowKey={(row) => row.name}
          selectedKey={selected}
          onRowClick={(row) => setSelected(row.name)}
        />
      </Section>

      <Section title="DotPlot">
        <DotPlot
          domain={[0.4, 1]}
          ticks={[0.4, 0.6, 0.8, 1]}
          rows={[
            { label: '+1 h', values: [{ model: 'GRU', value: 0.482 }, { model: 'TRANSFORMER', value: 0.53 }, { model: 'TRANSFORMER_MT', value: 0.528 }] },
            { label: '+6 h', values: [{ model: 'GRU', value: 0.777 }, { model: 'TRANSFORMER', value: 0.858 }, { model: 'TRANSFORMER_MT', value: 0.755 }], references: [0.81] },
            { label: '+24 h', values: [{ model: 'GRU', value: 0.96 }, { model: 'TRANSFORMER', value: 0.791 }, { model: 'TRANSFORMER_MT', value: 0.806 }] },
          ]}
        />
      </Section>

      <Section title="Glyphes">
        <div className="dev-ui__grid">
          <Panel className="dev-ui__panel">
            {MODEL_ORDER.map((type) => (
              <div key={type} className="dev-ui__glyph-row">
                <ModelGlyph type={type} size={11} />
                <ModelName type={type} />
                <span className="muted">{MODELS[type].architecture}</span>
              </div>
            ))}
          </Panel>
          <Panel className="dev-ui__panel">
            {ALERT_TYPES.map((type) => (
              <div key={type} className="dev-ui__glyph-row">
                <AlertGlyph type={type} />
                <span>{alertTypeLabel(type)}</span>
                {type === 'OUTLIER' ? <span className="mono signal">3,4 σ</span> : null}
                {type === 'MODEL_DRIFT' ? <span className="mono signal">×1,6</span> : null}
              </div>
            ))}
          </Panel>
          <Panel className="dev-ui__panel" predicted>
            <div className="dev-ui__glyph-row">
              <LiveDot connected={online} />
              <Button onClick={() => setOnline((v) => !v)}>{online ? 'Couper le flux' : 'Rétablir le flux'}</Button>
            </div>
            <div className="dev-ui__glyph-row muted">Mesure reçue {formatRelative(renderedAt - 2_000, renderedAt)}</div>
            {techView ? <div className="dev-ui__glyph-row mono muted">topic observation.ingested · 42 ms</div> : null}
          </Panel>
        </div>
      </Section>
    </div>
  )
}
