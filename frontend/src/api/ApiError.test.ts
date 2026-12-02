import { AxiosError, AxiosHeaders, type AxiosResponse } from 'axios'
import { describe, expect, it } from 'vitest'
import { toApiError } from './ApiError'

function axiosError(status: number, data: unknown): AxiosError<unknown> {
  const response: AxiosResponse<unknown> = {
    data,
    status,
    statusText: '',
    headers: new AxiosHeaders(),
    config: { headers: new AxiosHeaders() },
  }
  return new AxiosError('Request failed', undefined, undefined, undefined, response)
}

describe('toApiError', () => {
  it('converts a valid API error response', () => {
    const error = toApiError(
      axiosError(404, {
        timestamp: '2026-12-02T00:00:00',
        status: 404,
        error: 'Not Found',
        message: 'Workspace was not found.',
        path: '/api/workspaces',
      }),
    )

    expect(error.status).toBe(404)
    expect(error.message).toBe('Workspace was not found.')
    expect(error.path).toBe('/api/workspaces')
    expect(error.fieldErrors).toEqual({})
  })

  it('copies field errors from a valid API error response', () => {
    const error = toApiError(
      axiosError(400, {
        timestamp: '2026-12-02T00:00:00',
        status: 400,
        error: 'Bad Request',
        message: 'Validation failed.',
        path: '/api/workspaces',
        fieldErrors: { name: 'Name is required.' },
      }),
    )

    expect(error.fieldErrors).toEqual({ name: 'Name is required.' })
  })

  it('does not expose HTML gateway responses', () => {
    const error = toApiError(axiosError(502, '<html>Gateway error</html>'))

    expect(error.message).toBe('The server had a problem. Try again in a moment.')
    expect(error.message).not.toContain('<')
  })

  it('uses a generic message for malformed API error JSON', () => {
    const error = toApiError(
      axiosError(400, {
        timestamp: '2026-12-02T00:00:00',
        error: 'Bad Request',
        message: 12,
        path: '/api/workspaces',
      }),
    )

    expect(error.message).toBe('The request was not accepted.')
  })

  it.each([
    new AxiosError('Network Error', 'ERR_NETWORK'),
    new AxiosError('Request timed out', 'ECONNABORTED'),
  ])('converts network and timeout errors', (cause) => {
    const error = toApiError(cause)

    expect(error.status).toBe(0)
    expect(error.isNetworkError).toBe(true)
    expect(error.message).toBe('Cannot reach the server. Try again in a moment.')
  })

  it.each([new Error('Unexpected error'), 'Unexpected error'])(
    'converts non-Axios errors to a generic error',
    (cause) => {
      const error = toApiError(cause)

      expect(error.status).toBe(0)
      expect(error.isNetworkError).toBe(false)
      expect(error.message).toBe('Something went wrong. Try again.')
    },
  )
})
