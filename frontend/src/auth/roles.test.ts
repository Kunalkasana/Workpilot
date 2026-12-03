import { describe, expect, it } from 'vitest'
import type { Role } from './token'
import {
  assignableRoles,
  canChangeRoles,
  isStaff,
  roleLabel,
} from './roles'

interface RoleExpectation {
  role: Role
  label: string
  staff: boolean
  assignable: Role[]
  canChange: boolean
}

const roleExpectations: RoleExpectation[] = [
  {
    role: 'OWNER',
    label: 'Owner',
    staff: true,
    assignable: ['ADMIN', 'AGENT', 'CUSTOMER'],
    canChange: true,
  },
  {
    role: 'ADMIN',
    label: 'Admin',
    staff: true,
    assignable: ['AGENT', 'CUSTOMER'],
    canChange: false,
  },
  {
    role: 'AGENT',
    label: 'Agent',
    staff: true,
    assignable: [],
    canChange: false,
  },
  {
    role: 'CUSTOMER',
    label: 'Customer',
    staff: false,
    assignable: [],
    canChange: false,
  },
]

describe('roleLabel', () => {
  it.each(roleExpectations)('$role is labeled $label', ({ role, label }) => {
    expect(roleLabel(role)).toBe(label)
  })
})

describe('isStaff', () => {
  it.each(roleExpectations)('$role staff status is $staff', ({ role, staff }) => {
    expect(isStaff(role)).toBe(staff)
  })
})

describe('assignableRoles', () => {
  it.each(roleExpectations)(
    '$role can assign the expected roles',
    ({ role, assignable }) => {
      expect(assignableRoles(role)).toEqual(assignable)
    },
  )
})

describe('canChangeRoles', () => {
  it.each(roleExpectations)(
    '$role change permission is $canChange',
    ({ role, canChange }) => {
      expect(canChangeRoles(role)).toBe(canChange)
    },
  )
})
