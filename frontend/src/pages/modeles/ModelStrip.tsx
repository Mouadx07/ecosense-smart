import type { ModelInfo, ModelType } from '../../api/types'
import { MODELS } from '../../config/models'
import { ModelGlyph } from '../../ui'
import { HORIZONS, formatScore, type TestScores } from '../previsions/comparison'
import { bestBadge, metricNumber } from './modelCard'
import './ModelStrip.css'

interface ModelStripProps {
  scores: TestScores
  models: Partial<Record<ModelType, ModelInfo>>
  mainName: string
  unit: string
}

export function ModelStrip({ scores, models, mainName, unit }: ModelStripProps) {
  const largest = Math.max(0, ...scores.models.flatMap((s) => HORIZONS.map((h) => s.mae[h] ?? 0)))

  return (
    <section className="model-strip panel" aria-label="Modèles">
      {scores.models.map((s) => {
        const model = MODELS[s.model]
        const badge = model.extension ? null : bestBadge(scores.best, s.model)
        const seed = metricNumber(models[s.model], 'selected_seed')
        const caption = scores.source === 'seed_mean' ? scores.caption : `modèle servi${seed !== null ? ` · graine ${seed}` : ''}`
        return (
          <div key={s.model} className={model.extension ? 'model-strip__cell model-strip__cell--extension' : 'model-strip__cell'}>
            <div className="model-strip__head">
              <span className="model-strip__name">
                {model.extension ? <ModelGlyph type={s.model} size={10} /> : null}
                {model.label}
                {model.extension ? <span className="model-strip__extension">Extension</span> : null}
              </span>
              {badge ? <span className="model-strip__badge">{badge}</span> : null}
            </div>
            <span className="model-strip__architecture">{model.architecture}</span>
            <div className="model-strip__figure">
              <span className="model-strip__value">
                {formatScore(s.mae[6])}
                <span className="model-strip__unit"> {unit}</span>
              </span>
              <span className="model-strip__caption">
                erreur à +6 h sur {mainName} · {caption}
              </span>
              {scores.source === 'seed_mean' ? (
                <span className="model-strip__served">modèle servi : {formatScore(s.servedMae[6])}</span>
              ) : null}
            </div>
            <div className="model-strip__bars">
              {HORIZONS.map((h) => {
                const value = s.mae[h]
                const width = value !== null && largest > 0 ? (value / largest) * 100 : 0
                return (
                  <div key={h} className="model-strip__bar">
                    <span className="model-strip__horizon">+{h} h</span>
                    <span className="model-strip__track">
                      <span style={{ width: `${width}%` }} />
                    </span>
                    <span className="model-strip__bar-value">{formatScore(value)}</span>
                  </div>
                )
              })}
            </div>
          </div>
        )
      })}
    </section>
  )
}
