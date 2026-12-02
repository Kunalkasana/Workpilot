import { describe, expect, it } from 'vitest'
import {
  isExpired,
  parseToken,
  safeRedirectPath,
  type TokenClaims,
} from './token'

const claims: TokenClaims = {
  role: 'OWNER',
  workspaceId: '123e4567-e89b-12d3-a456-426614174000',
  exp: 1_700_000_000,
}

function makeToken(payload: object): string {
  const encodedPayload = btoa(JSON.stringify(payload))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '')
  return `e30.${encodedPayload}.signature`
}

describe('parseToken', () => {
  it('returns claims from a valid token', () => {
    expect(parseToken(makeToken(claims))).toEqual(claims)
  })

  it.each([
    ['garbage', 'garbage'],
    ['two segments', 'e30.eyJyb2xlIjoiT1dORVIifQ'],
    ['invalid JWT segment', `%%%.${makeToken(claims).split('.')[1]}.signature`],
    ['invalid JSON', 'e30.bm90LWpzb24.signature'],
    ['unknown role', makeToken({ ...claims, role: 'SUPERUSER' })],
    ['missing expiration', makeToken({ role: 'OWNER', workspaceId: claims.workspaceId })],
    ['non-string workspace ID', makeToken({ ...claims, workspaceId: 123 })],
  ])('returns null for %s', (_description, token) => {
    expect(parseToken(token)).toBeNull()
  })

  it('handles base64url characters and missing padding', () => {
    const plusPayload = { ...claims, marker: '">' }
    const slashPayload = { ...claims, marker: '"?' }
    const plusToken = makeToken(plusPayload)
    const slashToken = makeToken(slashPayload)

    expect(plusToken.split('.')[1]).toContain('-')
    expect(slashToken.split('.')[1]).toContain('_')
    expect(plusToken.split('.')[1]).not.toContain('=')
    expect(parseToken(plusToken)).toEqual(claims)
    expect(parseToken(slashToken)).toEqual(claims)
  })
})

describe('isExpired', () => {
  it('treats a token as expired at and after its expiration time', () => {
    expect(isExpired(claims, claims.exp * 1000)).toBe(true)
    expect(isExpired(claims, claims.exp * 1000 + 1)).toBe(true)
    expect(isExpired(claims, claims.exp * 1000 - 1)).toBe(false)
  })
})

describe('safeRedirectPath', () => {
  it.each(['/tickets', '/tickets?status=OPEN'])(
    'accepts the in-app path %s',
    (path) => {
      expect(safeRedirectPath(path)).toBe(path)
    },
  )

  it.each([
    '//evil.example',
    'https://evil.example',
    '/\\evil',
    'javascript:alert(1)',
    '',
    null,
    42,
  ])('uses the default for an unsafe redirect target', (value) => {
    expect(safeRedirectPath(value)).toBe('/tickets')
  })
})
