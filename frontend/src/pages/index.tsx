export { CapteursPage } from './capteurs/CapteursPage'
export { CartePage } from './carte/CartePage'
export { PrevisionsPage } from './previsions/PrevisionsPage'
import { PlaceholderPage } from './PlaceholderPage'

export const AlertesPage = () => (
  <PlaceholderPage title="Alertes" description="Alertes à traiter, acquittées et résolues" />
)

export const ModelesPage = () => (
  <PlaceholderPage title="Modèles" description="Architecture, résultats sur le jeu de test et suivi en service" />
)

export const PlateformePage = () => (
  <PlaceholderPage title="Plateforme" description="État des services, flux d'événements et traces" />
)

export const ReglesPage = () => (
  <PlaceholderPage title="Règles d'alerte" description="Seuils, probabilités et sensibilité des détections" />
)

export const AdminPage = () => (
  <PlaceholderPage title="Administration" description="Utilisateurs, rôles et import de mesures" />
)
