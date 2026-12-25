export class ApiRequestError extends Error {
  readonly status: number
  readonly code: number | string
  readonly data?: unknown

  constructor(
    message: string,
    init: {
      status: number
      code: number | string
      data?: unknown
      cause?: unknown
    },
  ) {
    super(message, init.cause === undefined ? undefined : { cause: init.cause })
    this.name = 'ApiRequestError'
    this.status = init.status
    this.code = init.code
    this.data = init.data
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function hasNonZeroCode(payload: unknown): boolean {
  return isRecord(payload) && typeof payload.code === 'number' && payload.code !== 0
}

function errorDetails(payload: unknown, status: number) {
  if (!isRecord(payload)) {
    return {
      code: status,
      message: `API request failed with HTTP ${status}`,
      data: payload,
    }
  }

  const code =
    typeof payload.code === 'number' || typeof payload.code === 'string' ? payload.code : status
  const message =
    typeof payload.message === 'string' ? payload.message : `API request failed with code ${code}`
  const data = 'data' in payload ? payload.data : payload

  return { code, message, data }
}

export async function apiRequest<T>(url: string, options?: RequestInit): Promise<T> {
  const headers = new Headers(options?.headers)
  if (!headers.has('accept')) headers.set('accept', 'application/json')

  let response: Response
  try {
    response = await fetch(url, {
      ...options,
      credentials: options?.credentials ?? 'include',
      headers,
    })
  } catch (cause) {
    throw new ApiRequestError('Network request failed', {
      status: 0,
      code: 'NETWORK_ERROR',
      cause,
    })
  }

  if (response.status === 204) return undefined as T

  let payload: unknown
  try {
    payload = await response.json()
  } catch (cause) {
    throw new ApiRequestError(`API returned invalid JSON with HTTP ${response.status}`, {
      status: response.status,
      code: 'INVALID_RESPONSE',
      cause,
    })
  }

  if (!response.ok || hasNonZeroCode(payload)) {
    const { code, message, data } = errorDetails(payload, response.status)
    throw new ApiRequestError(message, {
      status: response.status,
      code,
      data,
    })
  }

  return payload as T
}
