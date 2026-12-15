import { App } from './App'
import { useAuth } from './auth/authContext'
import { AlertStreamProvider } from './lib/AlertStream'
import { TechViewProvider } from './ui/TechView'

export function Providers() {
  const { hasRole } = useAuth()
  return (
    <TechViewProvider isAdmin={hasRole('ADMIN')}>
      <AlertStreamProvider>
        <App />
      </AlertStreamProvider>
    </TechViewProvider>
  )
}
