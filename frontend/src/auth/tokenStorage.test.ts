import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { loadStoredUser } from './tokenStorage'

const values = new Map<string, string>()
const storage = {
  getItem(key: string) {
    return values.get(key) ?? null
  },
  setItem(key: string, value: string) {
    values.set(key, value)
  },
  removeItem(key: string) {
    values.delete(key)
  },
}

function makeToken(exp: number): string {
  const payload = btoa(
    JSON.stringify({
      role: 'OWNER',
      workspaceId: '123e4567-e89b-12d3-a456-426614174000',
      exp,
    }),
  )
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '')
  return `e30.${payload}.signature`
}

function storeProfile(): void {
  values.set(
    'workpilot.profile',
    JSON.stringify({
      userId: 'user-id',
      fullName: 'Alex Example',
      email: 'alex@example.com',
    }),
  )
}

beforeEach(() => {
  values.clear()
  vi.stubGlobal('window', { localStorage: storage })
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('loadStoredUser', () => {
  it('clears malformed stored tokens and starts signed out', () => {
    values.set('workpilot.accessToken', 'garbage')
    storeProfile()

    expect(loadStoredUser()).toBeNull()
    expect(values.has('workpilot.accessToken')).toBe(false)
    expect(values.has('workpilot.profile')).toBe(false)
  })

  it('clears expired stored tokens and starts signed out', () => {
    values.set('workpilot.accessToken', makeToken(1))
    storeProfile()

    expect(loadStoredUser()).toBeNull()
    expect(values.has('workpilot.accessToken')).toBe(false)
    expect(values.has('workpilot.profile')).toBe(false)
  })
})
