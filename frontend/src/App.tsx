import { lazy, Suspense } from 'react'
import { createBrowserRouter, RouterProvider, type RouteObject } from 'react-router'
import { RequireRole } from './auth/RequireRole'
import { AppShell } from './layout/AppShell'
import { NotFoundPage } from './pages/NotFoundPage'
import {
  AdminPage,
  AlertesPage,
  CapteursPage,
  CartePage,
  ModelesPage,
  PlateformePage,
  PrevisionsPage,
  ReglesPage,
} from './pages'

const routes: RouteObject[] = [
  { index: true, element: <CartePage /> },
  { path: 'previsions', element: <PrevisionsPage /> },
  { path: 'alertes', element: <AlertesPage /> },
  { path: 'modeles', element: <ModelesPage /> },
  { path: 'capteurs', element: <CapteursPage /> },
  { path: 'plateforme', element: <RequireRole role="ADMIN"><PlateformePage /></RequireRole> },
  { path: 'regles', element: <RequireRole role="ADMIN"><ReglesPage /></RequireRole> },
  { path: 'admin', element: <RequireRole role="ADMIN"><AdminPage /></RequireRole> },
  { path: '*', element: <NotFoundPage /> },
]

if (import.meta.env.DEV) {
  const DevUiPage = lazy(() => import('./pages/DevUiPage'))
  routes.unshift({
    path: 'dev/ui',
    element: (
      <Suspense fallback={null}>
        <DevUiPage />
      </Suspense>
    ),
  })
}

const router = createBrowserRouter([{ path: '/', element: <AppShell />, children: routes }])

export function App() {
  return <RouterProvider router={router} />
}
