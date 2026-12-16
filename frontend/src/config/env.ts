export const API_URL = (import.meta.env.VITE_API_URL || 'http://localhost:8080').replace(/\/$/, '')
export const KEYCLOAK_URL = (import.meta.env.VITE_KEYCLOAK_URL || 'http://localhost:8180').replace(/\/$/, '')
export const KEYCLOAK_REALM = 'ecosense'
export const KEYCLOAK_CLIENT_ID = 'ecosense-frontend'
export const GRAFANA_URL = (import.meta.env.VITE_GRAFANA_URL || 'http://localhost:3000').replace(/\/$/, '')
export const ZIPKIN_URL = (import.meta.env.VITE_ZIPKIN_URL || 'http://localhost:9411').replace(/\/$/, '')
