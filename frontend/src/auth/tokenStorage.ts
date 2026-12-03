import type { Profile } from '../api/types'
import { isExpired, parseToken, type Role } from './token'

const TOKEN_KEY = 'workpilot.accessToken'
const PROFILE_KEY = 'workpilot.profile'

export interface StoredUser {
  profile: Profile
  role: Role
  workspaceId: string
}

export function getToken(): string | null {
  try {
    return window.localStorage.getItem(TOKEN_KEY)
  } catch {
    return null
  }
}

export function setSession(token: string, profile: Profile): boolean {
  try {
    window.localStorage.setItem(TOKEN_KEY, token)
    window.localStorage.setItem(PROFILE_KEY, JSON.stringify(profile))
    return true
  } catch {
    clearSession()
    return false
  }
}

function isProfile(value: unknown): value is Profile {
  return (
    typeof value === 'object' &&
    value !== null &&
    !Array.isArray(value) &&
    'userId' in value &&
    typeof value.userId === 'string' &&
    'fullName' in value &&
    typeof value.fullName === 'string' &&
    'email' in value &&
    typeof value.email === 'string'
  )
}

export function getProfile(): Profile | null {
  try {
    const storedProfile = window.localStorage.getItem(PROFILE_KEY)
    if (!storedProfile) {
      return null
    }

    const profile: unknown = JSON.parse(storedProfile)
    return isProfile(profile) ? profile : null
  } catch {
    return null
  }
}

export function clearSession(): void {
  try {
    window.localStorage.removeItem(TOKEN_KEY)
  } catch {
    // Storage may be unavailable.
  }

  try {
    window.localStorage.removeItem(PROFILE_KEY)
  } catch {
    // Storage may be unavailable.
  }
}

export function loadStoredUser(): StoredUser | null {
  const token = getToken()
  const profile = getProfile()
  const claims = token ? parseToken(token) : null

  if (!token || !profile || !claims || isExpired(claims, Date.now())) {
    clearSession()
    return null
  }

  return {
    profile,
    role: claims.role,
    workspaceId: claims.workspaceId,
  }
}
