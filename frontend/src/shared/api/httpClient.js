const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? '/api'

export async function request(path, options = {}) {
  const token = sessionStorage.getItem('hotel_access_token')
  const response = await fetch(`${API_BASE_URL}${path}`, {
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...options.headers,
    },
    ...options,
  })

  if (response.status === 204) return null

  const body = await response.json().catch(() => null)
  if (!response.ok) {
    throw new Error(body?.message ?? body?.error ?? `Error de API: ${response.status}`)
  }

  return body
}
