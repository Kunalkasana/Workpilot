import { client } from './client'
import type { AuthResponse } from './types'

export async function login(body: {
  email: string
  password: string
}): Promise<AuthResponse> {
  const response = await client.post<AuthResponse>('/api/auth/login', body)
  return response.data
}

export async function register(body: {
  fullName: string
  email: string
  password: string
}): Promise<AuthResponse> {
  const response = await client.post<AuthResponse>(
    '/api/auth/register',
    body,
  )
  return response.data
}
