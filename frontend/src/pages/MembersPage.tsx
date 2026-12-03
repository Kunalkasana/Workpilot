import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Alert, Button, Form, Table } from 'react-bootstrap'
import { ApiError } from '../api/ApiError'
import {
  addMember,
  changeMemberRole,
  listMembers,
  listWorkspaces,
} from '../api/workspaces'
import type { Member } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import {
  assignableRoles,
  canChangeRoles,
  isStaff,
  roleLabel,
} from '../auth/roles'
import type { Role } from '../auth/token'
import type { StoredUser } from '../auth/tokenStorage'

function getErrorMessage(error: unknown): string {
  return error instanceof ApiError
    ? error.message
    : 'Something went wrong. Try again.'
}

type MembersLoadState =
  | {
      workspaceId: string
      refreshVersion: number
      status: 'loaded'
      workspaceName: string
      members: Member[]
    }
  | {
      workspaceId: string
      refreshVersion: number
      status: 'error'
      message: string
    }

function MembersPage() {
  const { user } = useAuth()

  if (!user) {
    return null
  }

  return <MembersPageContent key={user.workspaceId} user={user} />
}

interface MembersPageContentProps {
  user: StoredUser
}

function MembersPageContent({ user }: MembersPageContentProps) {
  const workspaceId = user.workspaceId
  const [refreshVersion, setRefreshVersion] = useState(0)
  const [loadState, setLoadState] = useState<MembersLoadState | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [emailError, setEmailError] = useState<string | null>(null)
  const [successMessage, setSuccessMessage] = useState<string | null>(null)
  const [email, setEmail] = useState('')
  const [newRole, setNewRole] = useState<Role>('AGENT')
  const [adding, setAdding] = useState(false)
  const [savingUserId, setSavingUserId] = useState<string | null>(null)
  const [roleChangeError, setRoleChangeError] = useState<string | null>(null)
  const addInFlight = useRef(false)
  const roleChangeInFlight = useRef(false)
  const workspaceGeneration = useRef(0)

  useEffect(() => {
    if (!isStaff(user.role)) {
      return
    }

    let active = true
    const requestGeneration = ++workspaceGeneration.current

    Promise.all([listWorkspaces(), listMembers(workspaceId)])
      .then(([workspaces, result]) => {
        if (active && workspaceGeneration.current === requestGeneration) {
          setLoadState({
            workspaceId,
            refreshVersion,
            status: 'loaded',
            workspaceName:
              workspaces.find((workspace) => workspace.id === workspaceId)
                ?.name ?? 'Workspace',
            members: result,
          })
        }
      })
      .catch((error: unknown) => {
        if (active && workspaceGeneration.current === requestGeneration) {
          setLoadState({
            workspaceId,
            refreshVersion,
            status: 'error',
            message: getErrorMessage(error),
          })
        }
      })

    return () => {
      active = false
      if (workspaceGeneration.current === requestGeneration) {
        workspaceGeneration.current += 1
      }
    }
  }, [refreshVersion, user.role, workspaceId])

  const loadIsCurrent =
    loadState?.workspaceId === workspaceId &&
    loadState.refreshVersion === refreshVersion
  const loading = isStaff(user.role) && !loadIsCurrent
  const loadError =
    loadIsCurrent && loadState.status === 'error' ? loadState.message : null
  const members =
    loadIsCurrent && loadState.status === 'loaded' ? loadState.members : []
  const workspaceName =
    loadIsCurrent && loadState.status === 'loaded'
      ? loadState.workspaceName
      : 'Workspace'

  async function handleAddMember(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (addInFlight.current) {
      return
    }

    addInFlight.current = true
    const requestGeneration = workspaceGeneration.current
    const normalizedEmail = email.trim()
    setAdding(true)
    setActionError(null)
    setEmailError(null)
    setSuccessMessage(null)

    try {
      await addMember(workspaceId, { email: normalizedEmail, role: newRole })
      if (workspaceGeneration.current !== requestGeneration) {
        return
      }
      setEmail('')
      setSuccessMessage(
        `Added ${normalizedEmail} as ${roleLabel(newRole)}.`,
      )
      setRefreshVersion((version) => version + 1)
    } catch (error: unknown) {
      if (workspaceGeneration.current === requestGeneration) {
        setActionError(getErrorMessage(error))
        setEmailError(
          error instanceof ApiError ? error.fieldErrors.email ?? null : null,
        )
      }
    } finally {
      addInFlight.current = false
      setAdding(false)
    }
  }

  async function handleRoleChange(member: Member, selectedRole: Role) {
    if (roleChangeInFlight.current) {
      return
    }

    roleChangeInFlight.current = true
    const requestGeneration = workspaceGeneration.current
    setSavingUserId(member.userId)
    setRoleChangeError(null)

    try {
      await changeMemberRole(workspaceId, member.userId, selectedRole)
      if (workspaceGeneration.current === requestGeneration) {
        setRefreshVersion((version) => version + 1)
      }
    } catch (error: unknown) {
      if (workspaceGeneration.current === requestGeneration) {
        setRoleChangeError(getErrorMessage(error))
        setRefreshVersion((version) => version + 1)
      }
    } finally {
      roleChangeInFlight.current = false
      setSavingUserId(null)
    }
  }

  if (!isStaff(user.role)) {
    return (
      <section className="wp-panel">
        <p>Members are visible to staff only.</p>
      </section>
    )
  }

  const availableRoles = assignableRoles(user.role)

  return (
    <>
      <h1>Members</h1>
      <p>People in {workspaceName}</p>
      {loadError && (
        <Alert variant="danger">
          <div>{loadError}</div>
          <Button
            type="button"
            variant="link"
            className="p-0"
            onClick={() => setRefreshVersion((version) => version + 1)}
          >
            Try again
          </Button>
        </Alert>
      )}
      {actionError && <Alert variant="danger">{actionError}</Alert>}
      {roleChangeError && <Alert variant="danger">{roleChangeError}</Alert>}
      {successMessage && <Alert variant="success">{successMessage}</Alert>}

      {availableRoles.length > 0 && (
        <section className="wp-panel mb-4">
          <h2>Add member</h2>
          <Form onSubmit={handleAddMember}>
            <Form.Group className="mb-3" controlId="member-email">
              <Form.Label>Email</Form.Label>
              <Form.Control
                type="email"
                name="email"
                autoComplete="email"
                required
                value={email}
                isInvalid={Boolean(emailError)}
                disabled={adding}
                onChange={(event) => {
                  setEmail(event.target.value)
                  setEmailError(null)
                  setActionError(null)
                }}
              />
              <Form.Control.Feedback type="invalid">
                {emailError}
              </Form.Control.Feedback>
            </Form.Group>
            <Form.Group className="mb-3" controlId="member-role">
              <Form.Label>Role</Form.Label>
              <Form.Select
                value={newRole}
                disabled={adding}
                onChange={(event) => {
                  const role = availableRoles.find(
                    (candidate) => candidate === event.target.value,
                  )
                  if (role) {
                    setNewRole(role)
                  }
                }}
              >
                {availableRoles.map((role) => (
                  <option key={role} value={role}>
                    {roleLabel(role)}
                  </option>
                ))}
              </Form.Select>
            </Form.Group>
            <Button type="submit" variant="primary" disabled={adding}>
              Add member
            </Button>
          </Form>
        </section>
      )}

      {loading && <p>Loading members.</p>}
      {!loading && !loadError && (
        <section className="wp-panel">
          <Table responsive className="mb-0">
            <thead>
              <tr>
                <th scope="col">Name</th>
                <th scope="col">Email</th>
                <th scope="col">Role</th>
              </tr>
            </thead>
            <tbody>
              {members.map((member) => {
                const canEditRole =
                  canChangeRoles(user.role) && member.role !== 'OWNER'
                return (
                  <tr key={member.userId}>
                    <td>{member.fullName}</td>
                    <td>{member.email}</td>
                    <td>
                      {canEditRole ? (
                        <Form.Select
                          size="sm"
                          aria-label={`Role for ${member.fullName}`}
                          value={member.role}
                          disabled={savingUserId !== null}
                          onChange={(event) => {
                            const role = availableRoles.find(
                              (candidate) => candidate === event.target.value,
                            )
                            if (role && role !== member.role) {
                              void handleRoleChange(member, role)
                            }
                          }}
                        >
                          {availableRoles.map((role) => (
                            <option key={role} value={role}>
                              {roleLabel(role)}
                            </option>
                          ))}
                        </Form.Select>
                      ) : (
                        roleLabel(member.role)
                      )}
                      {savingUserId === member.userId && (
                        <span className="visually-hidden">Saving role</span>
                      )}
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </Table>
        </section>
      )}
    </>
  )
}

export default MembersPage
