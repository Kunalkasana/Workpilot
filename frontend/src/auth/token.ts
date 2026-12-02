export type Role = 'OWNER' | 'ADMIN' | 'AGENT' | 'CUSTOMER'

export interface TokenClaims {
  role: Role
  workspaceId: string
  exp: number
}

const roles: ReadonlySet<string> = new Set([
  'OWNER',
  'ADMIN',
  'AGENT',
  'CUSTOMER',
])
const BASE64URL_SEGMENT = /^[A-Za-z0-9_-]+={0,2}$/

function isRole(value: unknown): value is Role {
  return typeof value === 'string' && roles.has(value)
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function decodePayload(payload: string): unknown {
  if (!/^[A-Za-z0-9_-]*={0,2}$/.test(payload)) {
    return null
  }

  const unpaddedPayload = payload.replace(/=+$/, '')
  if (unpaddedPayload.length % 4 === 1) {
    return null
  }

  const base64 = unpaddedPayload
    .replace(/-/g, '+')
    .replace(/_/g, '/')
    .padEnd(unpaddedPayload.length + ((4 - (unpaddedPayload.length % 4)) % 4), '=')
  const binary = atob(base64)
  const bytes = Uint8Array.from(binary, (character) => character.charCodeAt(0))
  return JSON.parse(new TextDecoder().decode(bytes)) as unknown
}

export function parseToken(token: string): TokenClaims | null {
  try {
    const parts = token.split('.')
    if (
      parts.length !== 3 ||
      parts[0].length === 0 ||
      parts[1].length === 0 ||
      parts[2].length === 0 ||
      !BASE64URL_SEGMENT.test(parts[0]) ||
      !BASE64URL_SEGMENT.test(parts[2])
    ) {
      return null
    }

    const payload: unknown = decodePayload(parts[1])
    if (!isRecord(payload)) {
      return null
    }

    if (
      !isRole(payload.role) ||
      typeof payload.workspaceId !== 'string' ||
      typeof payload.exp !== 'number' ||
      !Number.isFinite(payload.exp)
    ) {
      return null
    }

    return {
      role: payload.role,
      workspaceId: payload.workspaceId,
      exp: payload.exp,
    }
  } catch {
    return null
  }
}

export function isExpired(claims: TokenClaims, nowMs: number): boolean {
  return claims.exp * 1000 <= nowMs
}

export function safeRedirectPath(value: unknown): string {
  if (
    typeof value !== 'string' ||
    !value.startsWith('/') ||
    value.startsWith('//') ||
    /[\\\s]/.test(value)
  ) {
    return '/tickets'
  }
  return value
}
