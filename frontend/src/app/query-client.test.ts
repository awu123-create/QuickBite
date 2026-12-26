import { createAppQueryClient, shouldRetryQuery } from '@/app/query-client'
import { ApiRequestError } from '@/shared/api/request'
import { describe, expect, it } from 'vitest'

function apiError(status: number): ApiRequestError {
  return new ApiRequestError(`HTTP ${status}`, { status, code: status })
}

describe('shouldRetryQuery', () => {
  it.each([400, 401, 403, 409])('does not retry HTTP %i client errors', (status) => {
    expect(shouldRetryQuery(0, apiError(status))).toBe(false)
  })

  it.each([0, 500])('retries HTTP %i failures at most once', (status) => {
    expect(shouldRetryQuery(0, apiError(status))).toBe(true)
    expect(shouldRetryQuery(1, apiError(status))).toBe(false)
  })

  it('retries an unknown error at most once', () => {
    expect(shouldRetryQuery(0, new Error('Unexpected failure'))).toBe(true)
    expect(shouldRetryQuery(1, new Error('Unexpected failure'))).toBe(false)
  })
})

describe('createAppQueryClient', () => {
  it('uses the shared query defaults and never retries mutations', () => {
    const defaults = createAppQueryClient().getDefaultOptions()

    expect(defaults.queries).toMatchObject({
      staleTime: 30_000,
      retry: shouldRetryQuery,
    })
    expect(defaults.mutations).toMatchObject({
      retry: false,
      throwOnError: false,
    })
  })

  it('creates independent caches for each client instance', () => {
    const first = createAppQueryClient()
    const second = createAppQueryClient()

    first.setQueryData(['health'], 'first client')

    expect(first.getQueryData(['health'])).toBe('first client')
    expect(second.getQueryData(['health'])).toBeUndefined()
  })
})
