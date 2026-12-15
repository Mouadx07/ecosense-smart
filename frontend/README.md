# frontend

Interface web d'EcoSense Smart (React + TypeScript, Vite). Connexion via Keycloak, appels à l'API par la gateway.

## Lancer

Prérequis : Node 22+, Keycloak (8180) et api-gateway (8080) démarrés (`docker compose --profile core up -d`).

```bash
npm install
cp .env.example .env.local   # facultatif : VITE_API_URL, VITE_KEYCLOAK_URL
npm run dev                  # http://localhost:5173 (port imposé par le client Keycloak)
```

Comptes de démonstration du realm `ecosense` : `viewer`, `analyst`, `admin` (mot de passe identique à l'identifiant).
En développement, `/dev/ui` affiche tous les composants partagés avec des données d'exemple.

## Tester

```bash
npm run lint
npm test
npm run build
```

`npm run gen:api` régénère les types de `src/api/generated/` à partir des contrats `../api/*.openapi.yaml`.
