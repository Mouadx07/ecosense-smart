import type { ComponentType } from 'react'
import { NavLink } from 'react-router'
import { Activity, Bell, Box, LayoutGrid, LogOut, Map as MapIcon, Settings, SlidersHorizontal, TrendingUp } from 'lucide-react'
import type { LucideProps } from 'lucide-react'
import './Rail.css'

interface RailItem {
  to: string
  label: string
  icon: ComponentType<LucideProps>
  adminOnly?: boolean
  badge?: number
}

const RAIL_TOP: RailItem[] = [
  { to: '/', label: 'Carte', icon: MapIcon },
  { to: '/previsions', label: 'Prévisions', icon: TrendingUp },
  { to: '/alertes', label: 'Alertes', icon: Bell },
  { to: '/modeles', label: 'Modèles', icon: Box },
  { to: '/plateforme', label: 'Plateforme', icon: LayoutGrid, adminOnly: true },
]

const RAIL_BOTTOM: RailItem[] = [
  { to: '/capteurs', label: 'Capteurs', icon: Activity },
  { to: '/regles', label: 'Règles', icon: SlidersHorizontal, adminOnly: true },
  { to: '/admin', label: 'Administration', icon: Settings, adminOnly: true },
]

interface RailProps {
  isAdmin: boolean
  openAlerts?: number
  onLogout?: () => void
}

function RailLink({ item, badge }: { item: RailItem; badge?: number }) {
  const Icon = item.icon
  const label = badge ? `${item.label} · ${badge} à traiter` : item.label
  return (
    <NavLink to={item.to} end={item.to === '/'} className="rail__item" aria-label={label}>
      <Icon size={18} strokeWidth={1.7} aria-hidden />
      {badge ? <span className="rail__badge">{badge > 99 ? '99+' : badge}</span> : null}
      <span className="rail__tip" role="tooltip">{item.label}</span>
    </NavLink>
  )
}

export function Rail({ isAdmin, openAlerts, onLogout }: RailProps) {
  const visible = (item: RailItem) => isAdmin || !item.adminOnly
  return (
    <nav className="rail" aria-label="Navigation">
      {RAIL_TOP.filter(visible).map((item) => (
        <RailLink key={item.to} item={item} badge={item.to === '/alertes' ? openAlerts : undefined} />
      ))}
      <span className="rail__separator" aria-hidden />
      {RAIL_BOTTOM.filter(visible).map((item) => (
        <RailLink key={item.to} item={item} />
      ))}
      {onLogout ? (
        <>
          <span className="rail__separator" aria-hidden />
          <button type="button" className="rail__item" aria-label="Se déconnecter" onClick={onLogout}>
            <LogOut size={18} strokeWidth={1.7} aria-hidden />
            <span className="rail__tip" role="tooltip">Se déconnecter</span>
          </button>
        </>
      ) : null}
    </nav>
  )
}
