import type { Role } from '../auth/token'

export interface ApiErrorBody {
  timestamp: string
  status: number
  error: string
  message: string
  path: string
  fieldErrors?: Record<string, string>
}

export interface AuthResponse {
  userId: string
  fullName: string
  email: string
  accessToken: string
  tokenType: string
}

export interface Profile {
  userId: string
  fullName: string
  email: string
}

export interface Workspace {
  id: string
  name: string
  slug: string
  role: Role
}

export interface Member {
  userId: string
  fullName: string
  email: string
  role: Role
}
