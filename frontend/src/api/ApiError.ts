import axios from 'axios'
import type { ApiErrorBody } from './types'

const NETWORK_MESSAGE = 'Cannot reach the server. Try again in a moment.'
const GENERIC_MESSAGE = 'Something went wrong. Try again.'
const SERVER_MESSAGE = 'The server had a problem. Try again in a moment.'
const REQUEST_MESSAGE = 'The request was not accepted.'

export class ApiError extends Error {
  readonly status: number
  readonly error: string
  readonly path: string
  readonly fieldErrors: Record<string, string>
  readonly isNetworkError: boolean

  constructor(
    message: string,
    status: number,
    error: string,
    path: string,
    fieldErrors: Record<string, string> = {},
    isNetworkError = false,
  ) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.error = error
    this.path = path
    this.fieldErrors = fieldErrors
    this.isNetworkError = isNetworkError
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function isStringRecord(value: unknown): value is Record<string, string> {
  return (
    isRecord(value) &&
    Object.values(value).every((field) => typeof field === 'string')
  )
}

function isApiErrorBody(value: unknown, status: number): value is ApiErrorBody {
  return (
    isRecord(value) &&
    typeof value.timestamp === 'string' &&
    typeof value.status === 'number' &&
    value.status === status &&
    typeof value.error === 'string' &&
    typeof value.message === 'string' &&
    typeof value.path === 'string' &&
    (value.fieldErrors === undefined || isStringRecord(value.fieldErrors))
  )
}

function getFallbackMessage(status: number): string {
  return status >= 500 ? SERVER_MESSAGE : REQUEST_MESSAGE
}

export function toApiError(error: unknown): ApiError {
  if (!axios.isAxiosError<unknown>(error)) {
    return new ApiError(GENERIC_MESSAGE, 0, '', '', {}, false)
  }

  const response = error.response

  if (!response) {
    return new ApiError(NETWORK_MESSAGE, 0, '', '', {}, true)
  }

  if (isApiErrorBody(response.data, response.status)) {
    return new ApiError(
      response.data.message,
      response.status,
      response.data.error,
      response.data.path,
      response.data.fieldErrors ?? {},
    )
  }

  return new ApiError(
    getFallbackMessage(response.status),
    response.status,
    'Request failed',
    '',
  )
}
