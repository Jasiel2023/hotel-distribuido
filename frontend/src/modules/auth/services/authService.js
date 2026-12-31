import { request } from '../../../shared/api/httpClient.js'

const TOKEN_KEY = 'hotel_access_token'
const SESSION_KEY = 'hotel_session'

export async function login(credentials) {
  const response = await request('/auth/login', {
    method: 'POST',
    body: JSON.stringify(credentials),
  })
  const token = response.accessToken ?? response.token
  if (!token) {
    throw new Error('El servicio de autenticacion no devolvio un token')
  }

  const claims = decodeToken(token)
  const session = {
    token,
    name: response.usuario?.nombre ?? response.user?.name ?? claims.name ?? claims.sub,
    roles: normalizeRoles(response.roles ?? response.usuario?.roles ?? claims.roles),
  }
  sessionStorage.setItem(TOKEN_KEY, token)
  sessionStorage.setItem(SESSION_KEY, JSON.stringify(session))
  return session
}

export function getSession() {
  const stored = sessionStorage.getItem(SESSION_KEY)
  if (!stored) return null
  try {
    const session = JSON.parse(stored)
    if (!session.token || isExpired(session.token)) {
      logout()
      return null
    }
    return session
  } catch {
    logout()
    return null
  }
}

export function logout() {
  sessionStorage.removeItem(TOKEN_KEY)
  sessionStorage.removeItem(SESSION_KEY)
}

function normalizeRoles(roles) {
  const values = Array.isArray(roles) ? roles : roles ? [roles] : []
  return values.map((role) => String(role).replace(/^ROLE_/, '').toUpperCase())
}

function decodeToken(token) {
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    return JSON.parse(atob(payload))
  } catch {
    throw new Error('El token recibido no tiene un formato valido')
  }
}

function isExpired(token) {
  try {
    return decodeToken(token).exp * 1000 <= Date.now()
  } catch {
    return true
  }
}
