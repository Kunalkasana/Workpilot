import axios, { type AxiosInstance } from 'axios'
import { toApiError } from './ApiError'
import { clearSession, getToken } from '../auth/tokenStorage'

export const client: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080',
  timeout: 10000,
  headers: {
    'Content-Type': 'application/json',
  },
})

client.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.set('Authorization', `Bearer ${token}`)
  } else {
    config.headers.delete('Authorization')
  }
  return config
})

client.interceptors.response.use(
  (response) => response,
  (error: unknown) => {
    if (
      axios.isAxiosError<unknown>(error) &&
      error.response?.status === 401 &&
      error.config?.headers.has('Authorization')
    ) {
      clearSession()
      window.dispatchEvent(new Event('workpilot:unauthorized'))
    }

    return Promise.reject(toApiError(error))
  },
)
