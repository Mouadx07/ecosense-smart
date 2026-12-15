import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import './styles/global.css'
import { AuthProvider } from './auth/AuthProvider'
import { initKeycloak } from './auth/keycloak'
import { ApiError } from './api/client'
import { Providers } from './Providers'

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 15_000,
      refetchOnWindowFocus: false,
      retry: (count, error) => !(error instanceof ApiError && error.status < 500) && count < 2,
    },
  },
})

const root = createRoot(document.getElementById('root')!)

initKeycloak()
  .then(() => {
    root.render(
      <StrictMode>
        <QueryClientProvider client={queryClient}>
          <AuthProvider>
            <Providers />
          </AuthProvider>
        </QueryClientProvider>
      </StrictMode>,
    )
  })
  .catch(() => {
    root.render(
      <p style={{ padding: 24, color: 'var(--text-2)' }}>
        Connexion au serveur d'authentification impossible. Vérifiez que Keycloak est démarré puis rechargez la page.
      </p>,
    )
  })
