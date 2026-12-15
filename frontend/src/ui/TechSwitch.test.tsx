import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { TechSwitch } from './TechSwitch'
import { TechViewProvider } from './TechView'
import { resolveTechView, TECH_VIEW_STORAGE_KEY, useTechView } from './techViewState'

function Probe() {
  return <output>{String(useTechView().enabled)}</output>
}

function render(isAdmin: boolean) {
  return renderToStaticMarkup(
    <TechViewProvider isAdmin={isAdmin}>
      <Probe />
      <TechSwitch />
    </TechViewProvider>,
  )
}

describe('technical view', () => {
  beforeEach(() => {
    const store = new Map<string, string>([[TECH_VIEW_STORAGE_KEY, 'true']])
    vi.stubGlobal('localStorage', {
      getItem: (key: string) => store.get(key) ?? null,
      setItem: (key: string, value: string) => store.set(key, value),
    })
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('stays off for a VIEWER even when localStorage says true', () => {
    const html = render(false)
    expect(html).toContain('<output>false</output>')
    expect(html).not.toContain('Vue technique')
  })

  it('follows the stored choice for an ADMIN', () => {
    const html = render(true)
    expect(html).toContain('<output>true</output>')
    expect(html).toContain('Vue technique')
  })

  it('resolves the stored value by role', () => {
    expect(resolveTechView('true', false)).toBe(false)
    expect(resolveTechView('true', true)).toBe(true)
    expect(resolveTechView(null, true)).toBe(false)
  })
})
