import type { Role } from './token'

const ROLE_LABELS: Record<Role, string> = {
  OWNER: 'Owner',
  ADMIN: 'Admin',
  AGENT: 'Agent',
  CUSTOMER: 'Customer',
}

const ASSIGNABLE_ROLES: Record<Role, Role[]> = {
  OWNER: ['ADMIN', 'AGENT', 'CUSTOMER'],
  ADMIN: ['AGENT', 'CUSTOMER'],
  AGENT: [],
  CUSTOMER: [],
}

export function roleLabel(role: Role): string {
  return ROLE_LABELS[role]
}

export function isStaff(role: Role): boolean {
  return role !== 'CUSTOMER'
}

export function assignableRoles(callerRole: Role): Role[] {
  return [...ASSIGNABLE_ROLES[callerRole]]
}

export function canChangeRoles(callerRole: Role): boolean {
  return callerRole === 'OWNER'
}
