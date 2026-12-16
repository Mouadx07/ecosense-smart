export { AdminPage } from './admin/AdminPage'
export { AlertesPage } from './alertes/AlertesPage'
export { CapteursPage } from './capteurs/CapteursPage'
export { CartePage } from './carte/CartePage'
export { PrevisionsPage } from './previsions/PrevisionsPage'
export { ReglesPage } from './regles/ReglesPage'
import { PlaceholderPage } from './PlaceholderPage'

export const ModelesPage = () => (
  <PlaceholderPage title="Modèles" description="Architecture, résultats sur le jeu de test et suivi en service" />
)

export const PlateformePage = () => (
  <PlaceholderPage title="Plateforme" description="État des services, flux d'événements et traces" />
)
