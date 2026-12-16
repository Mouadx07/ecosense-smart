import { Outlet, useLocation } from 'react-router'
import { useAuth } from '../auth/authContext'
import { useOpenAlerts } from '../lib/useOpenAlerts'
import { Rail } from '../ui/Rail'
import './AppShell.css'

export function AppShell() {
  const { hasRole, logout } = useAuth()
  const { count } = useOpenAlerts()
  const onMap = useLocation().pathname === '/'
  return (
    <div className={onMap ? 'app-shell app-shell--map' : 'app-shell'}>
      <aside className="app-shell__rail">
        <Rail isAdmin={hasRole('ADMIN')} openAlerts={count} onLogout={() => void logout()} />
      </aside>
      <main className="app-shell__main">
        <Outlet />
      </main>
    </div>
  )
}
