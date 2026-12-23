import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import type { ReferenceScores } from '../previsions/comparison'
import type { Verdict } from './modelCard'
import { VerdictPanel } from './VerdictPanel'

const h = (a: number, b: number, c: number) => ({ 1: a, 6: b, 24: c })

const verdict: Verdict = {
  kind: 'same-window',
  window: 48,
  rows: [
    { model: 'GRU', windowSize: 48, mae: h(0.4844, 0.784, 0.9188) },
    { model: 'TRANSFORMER', windowSize: 48, mae: h(0.5499, 0.9004, 0.8409) },
  ],
  sentence: 'Le GRU fait mieux à +1 h et +6 h, le Transformer à +24 h',
  tuned: null,
}

const references: ReferenceScores[] = [
  { key: 'persistence', label: 'Persistance', mae: h(0.5147, 1.3817, 0.7855) },
  { key: 'same_hour_yesterday', label: 'Même heure la veille', mae: h(0.7745, 0.7766, 0.7855) },
]

const render = (value: Verdict | null, baselines: ReferenceScores[]) =>
  renderToStaticMarkup(<VerdictPanel verdict={value} references={baselines} mainName="CO" unit="mg/m³" caption="moyenne de 3 graines" />)

const highlighted = (html: string) => [...html.matchAll(/verdict__best">([^<]+)</g)].map((m) => m[1])

describe('VerdictPanel', () => {
  it('lists the baselines under the models without highlighting them', () => {
    const html = render(verdict, references)
    const order = ['GRU <', 'Transformer <', 'Persistance<', 'Même heure la veille<'].map((label) => html.indexOf(label))
    expect(order.every((position) => position > 0)).toBe(true)
    expect(order).toEqual([...order].sort((a, b) => a - b))
    expect(html).toContain('<td>1,382</td>')
    expect(html).toContain('<td>0,786</td>')
    expect(highlighted(html)).toEqual(['0,484', '0,784', '0,841'])
  })

  it('compares the baselines with the two rows of the table', () => {
    expect(render(verdict, references)).toContain('Une référence simple fait aussi bien ou mieux que les deux modèles à +6 h et +24 h.')
  })

  it('shows neither rows nor sentence when the card has no baseline', () => {
    const html = render(verdict, [])
    expect(html).not.toContain('verdict__references')
    expect(html).not.toContain('référence simple')
  })

  it('says when the model cards are missing', () => {
    expect(render(null, references)).toContain('Fiches GRU et Transformer indisponibles')
  })
})
