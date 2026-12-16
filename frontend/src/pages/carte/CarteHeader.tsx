import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { Bell, Globe } from 'lucide-react'
import { useAuth } from '../../auth/authContext'
import { LiveDot, TechSwitch } from '../../ui'
import './CarteHeader.css'

function initials(username: string): string {
  const parts = username.split(/[\s._@-]+/).filter(Boolean)
  const letters = parts.length > 1 ? parts[0][0] + parts[1][0] : username.slice(0, 2)
  return letters.toUpperCase()
}

interface CarteHeaderProps {
  stations: number
  variables: number
  openAlerts: number
  connected: boolean
}

export function CarteHeader({ stations, variables, openAlerts, connected }: CarteHeaderProps) {
  const { username, logout } = useAuth()
  const [menuOpen, setMenuOpen] = useState(false)
  const menuRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!menuOpen) return
    const close = (event: MouseEvent | KeyboardEvent) => {
      if (event instanceof KeyboardEvent ? event.key === 'Escape' : !menuRef.current?.contains(event.target as Node)) setMenuOpen(false)
    }
    document.addEventListener('mousedown', close)
    document.addEventListener('keydown', close)
    return () => {
      document.removeEventListener('mousedown', close)
      document.removeEventListener('keydown', close)
    }
  }, [menuOpen])

  return (
    <header className="carte-header">
      <div className="carte-header__brand carte-pill">
        <Globe size={20} strokeWidth={1.5} aria-hidden />
        <span className="carte-header__name">EcoSense</span>
        <span className="carte-header__scope">
          Europe centrale · {stations} {stations > 1 ? 'stations' : 'station'} · {variables} variables
        </span>
      </div>
      <div className="carte-header__actions">
        <TechSwitch />
        <span className="carte-pill carte-header__live">
          <LiveDot connected={connected} />
        </span>
        <Link
          to="/alertes?statut=a-traiter"
          className="carte-pill carte-header__icon"
          aria-label={openAlerts ? `Alertes : ${openAlerts} à traiter` : 'Alertes : aucune à traiter'}
        >
          <Bell size={18} strokeWidth={1.7} aria-hidden />
          {openAlerts > 0 ? <span className="carte-header__badge">{openAlerts > 99 ? '99+' : openAlerts}</span> : null}
        </Link>
        <div className="carte-header__user" ref={menuRef}>
          <button
            type="button"
            className="carte-pill carte-header__icon"
            aria-haspopup="menu"
            aria-expanded={menuOpen}
            aria-label={`Compte ${username}`}
            onClick={() => setMenuOpen((open) => !open)}
          >
            {initials(username || '?')}
          </button>
          {menuOpen ? (
            <div className="carte-header__menu" role="menu">
              <button type="button" role="menuitem" onClick={() => void logout()}>
                Se déconnecter
              </button>
            </div>
          ) : null}
        </div>
      </div>
    </header>
  )
}
