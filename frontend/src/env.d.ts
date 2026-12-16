interface ImportMetaEnv {
  readonly VITE_API_URL?: string
  readonly VITE_KEYCLOAK_URL?: string
  readonly VITE_GRAFANA_URL?: string
  readonly VITE_ZIPKIN_URL?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
