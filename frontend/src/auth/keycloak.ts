import Keycloak from 'keycloak-js'
import { KEYCLOAK_CLIENT_ID, KEYCLOAK_REALM, KEYCLOAK_URL } from '../config/env'

export const keycloak = new Keycloak({
  url: KEYCLOAK_URL,
  realm: KEYCLOAK_REALM,
  clientId: KEYCLOAK_CLIENT_ID,
})

const MIN_VALIDITY_S = 30

function backToLogin(): Promise<never> {
  void keycloak.login()
  return new Promise<never>(() => {})
}

export async function initKeycloak(): Promise<void> {
  keycloak.onTokenExpired = () => {
    keycloak.updateToken(MIN_VALIDITY_S).catch(backToLogin)
  }
  await keycloak.init({
    onLoad: 'login-required',
    pkceMethod: 'S256',
    checkLoginIframe: false,
  })
}

/** Returns a token valid for at least 30 s, refreshing it first if needed. */
export async function getValidToken(): Promise<string> {
  try {
    await keycloak.updateToken(MIN_VALIDITY_S)
  } catch {
    return backToLogin()
  }
  if (!keycloak.token) return backToLogin()
  return keycloak.token
}

/** Forces a refresh, e.g. after a 401 on a long-lived stream. */
export async function refreshToken(): Promise<string> {
  try {
    await keycloak.updateToken(-1)
  } catch {
    return backToLogin()
  }
  return keycloak.token ?? backToLogin()
}

export function logout(): Promise<void> {
  return keycloak.logout({ redirectUri: `${window.location.origin}/` })
}
