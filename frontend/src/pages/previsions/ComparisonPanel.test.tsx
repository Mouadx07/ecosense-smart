import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import type { ProductionRow } from './comparison'
import { ComparisonPanel } from './ComparisonPanel'

const production: ProductionRow[] = [
  {
    model: 'GRU',
    mae: { 1: 0.609, 6: 0.544, 24: null },
    rmse: { 1: 1.013, 6: 0.736, 24: null },
    coverage: { 1: 0.91, 6: 0.95, 24: null },
  },
]

const render = (props: Partial<Parameters<typeof ComparisonPanel>[0]>) =>
  renderToStaticMarkup(
    <MemoryRouter>
      <ComparisonPanel dataset="JENA_CLIMATE" production={production} productionAllowed productionError={undefined} {...props} />
    </MemoryRouter>,
  )

describe('ComparisonPanel', () => {
  it('shows the production errors and links to the models of the dataset', () => {
    const html = render({})
    expect(html).toContain('href="/modeles?jeu=JENA_CLIMATE"')
    expect(html).toContain('0,609')
    expect(html).toContain('1,013')
    expect(html).toMatch(/95\s%/)
    expect(html).toContain('—')
  })

  it('has no link until the dataset of the station is known', () => {
    expect(render({ dataset: undefined })).not.toContain('Comparer les modèles')
  })

  it('keeps the errors for analysts', () => {
    const html = render({ productionAllowed: false })
    expect(html).toContain('Réservé aux analystes')
    expect(html).not.toContain('0,609')
  })

  it('shows why the errors could not be loaded', () => {
    expect(render({ productionError: 'Service indisponible' })).toContain('Service indisponible')
  })
})
