const TOKEN_KEY = 'copro.token'

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY)
}

export function setToken(token: string | null): void {
  if (token) {
    localStorage.setItem(TOKEN_KEY, token)
  } else {
    localStorage.removeItem(TOKEN_KEY)
  }
}

export class ApiError extends Error {
  status: number

  constructor(status: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

interface RequestOptions {
  method?: string
  body?: unknown
}

export function buildQuery(params: Record<string, string | undefined | null>): string {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') {
      search.set(key, value)
    }
  }
  const qs = search.toString()
  return qs ? `?${qs}` : ''
}

async function throwApiError(response: Response, path: string): Promise<never> {
  let message = `Erreur ${response.status}`
  try {
    const data = await response.json()
    if (typeof data?.error === 'string') {
      message = data.error
    } else if (typeof data?.detail === 'string') {
      message = data.detail
    }
  } catch {
    // Reponse sans JSON : on garde le message par defaut.
  }
  if (response.status === 401 && path !== '/api/auth/login') {
    setToken(null)
  }
  throw new ApiError(response.status, message)
}

function authHeaders(): Record<string, string> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  const token = getToken()
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }
  return headers
}

export async function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const headers = authHeaders()
  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }

  let response: Response
  try {
    response = await fetch(path, {
      method: options.method ?? 'GET',
      headers,
      body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    })
  } catch {
    throw new ApiError(0, 'network')
  }

  if (!response.ok) {
    await throwApiError(response, path)
  }

  if (response.status === 204) {
    return undefined as T
  }
  return (await response.json()) as T
}

export async function apiUpload<T>(path: string, formData: FormData): Promise<T> {
  let response: Response
  try {
    response = await fetch(path, {
      method: 'POST',
      headers: authHeaders(),
      body: formData,
    })
  } catch {
    throw new ApiError(0, 'network')
  }

  if (!response.ok) {
    await throwApiError(response, path)
  }
  return (await response.json()) as T
}

export async function apiBlob(path: string): Promise<Blob> {
  let response: Response
  try {
    response = await fetch(path, { headers: { Authorization: `Bearer ${getToken() ?? ''}` } })
  } catch {
    throw new ApiError(0, 'network')
  }

  if (!response.ok) {
    await throwApiError(response, path)
  }
  return response.blob()
}
