import { MODELS } from '../../config/models'
import { formatNumber } from '../../lib/format'
import { Panel } from '../../ui'
import { HORIZONS, formatScore, type ReferenceScores } from '../previsions/comparison'
import { baselineSentence, type Verdict } from './modelCard'
import './VerdictPanel.css'

interface VerdictPanelProps {
  verdict: Verdict | null
  references: ReferenceScores[]
  mainName: string
  unit: string
  /** Where the Transformer's numbers come from (« moyenne de 3 graines (42, 123, 456) »). */
  caption: string
}

export function VerdictPanel({ verdict, references, mainName, unit, caption }: VerdictPanelProps) {
  const lowest = (h: (typeof HORIZONS)[number]) => {
    if (!verdict) return null
    const values = verdict.rows.map((r) => r.mae[h]).filter((v): v is number => v !== null)
    return values.length === 2 && values[0] !== values[1] ? Math.min(...values) : null
  }

  const baselines = verdict ? baselineSentence(references, verdict.rows[0].mae, verdict.rows[1].mae) : null

  return (
    <Panel className="verdict" aria-labelledby="verdict-title">
      <div className="verdict__head">
        <h2 id="verdict-title">GRU vs Transformer — même protocole</h2>
        <span className="verdict__scope">
          {verdict?.kind === 'same-window'
            ? `mêmes variables, même fenêtre (${verdict.window} h), mêmes horizons · erreur moyenne sur ${mainName} en ${unit} · ${caption}`
            : `erreur moyenne sur ${mainName} en ${unit} · ${caption}`}
        </span>
      </div>

      {verdict ? (
        <>
          <table className="verdict__table">
            <thead>
              <tr>
                <th scope="col">
                  <span className="visually-hidden">Modèle</span>
                </th>
                {HORIZONS.map((h) => (
                  <th key={h} scope="col">
                    +{h} h
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {verdict.rows.map((row) => (
                <tr key={row.model}>
                  <th scope="row">
                    {MODELS[row.model].label} <span className="verdict__window">{row.windowSize} h</span>
                  </th>
                  {HORIZONS.map((h) => (
                    <td key={h} className={row.mae[h] !== null && row.mae[h] === lowest(h) ? 'verdict__best' : undefined}>
                      {formatScore(row.mae[h])}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
            {references.length ? (
              <tbody className="verdict__references">
                {references.map((reference) => (
                  <tr key={reference.key}>
                    <th scope="row">{reference.label}</th>
                    {HORIZONS.map((h) => (
                      <td key={h}>{formatScore(reference.mae[h])}</td>
                    ))}
                  </tr>
                ))}
              </tbody>
            ) : null}
          </table>
          {verdict.sentence ? <p className="verdict__sentence">{verdict.sentence}.</p> : null}
          {baselines ? <p className="verdict__sentence">{baselines}.</p> : null}
          {verdict.kind === 'same-window' && verdict.tuned ? (
            <p className="verdict__note">
              Fenêtre optimisée par modèle : GRU {verdict.tuned.window} h → {formatScore(verdict.tuned.mae6)} à +6 h
            </p>
          ) : null}
          {verdict.kind === 'different-windows' ? (
            <p className="verdict__note verdict__note--warning">
              fenêtres différentes : GRU {verdict.gruWindow} h, Transformer {verdict.transformerWindow} h — comparaison à fenêtre égale non
              disponible
              {verdict.tuning
                ? ` · au réglage, GRU ${verdict.transformerWindow} h : ${formatNumber(verdict.tuning.other, 3)} contre ${formatNumber(verdict.tuning.own, 3)} à ${verdict.gruWindow} h`
                : ''}
            </p>
          ) : null}
        </>
      ) : (
        <p className="verdict__note">Fiches GRU et Transformer indisponibles pour ce jeu de données.</p>
      )}
    </Panel>
  )
}
