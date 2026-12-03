import { useEffect, useRef, useState } from 'react'
import { NavDropdown } from 'react-bootstrap'
import { ApiError } from '../api/ApiError'
import { listWorkspaces, switchWorkspace } from '../api/workspaces'
import type { Workspace } from '../api/types'
import { roleLabel } from '../auth/roles'
import { useAuth } from '../auth/AuthContext'

interface WorkspaceSwitcherProps {
  workspaceId: string
}

type WorkspaceLoadState =
  | { workspaceId: string; status: 'loaded'; workspaces: Workspace[] }
  | { workspaceId: string; status: 'error'; message: string }

function WorkspaceSwitcher({ workspaceId }: WorkspaceSwitcherProps) {
  const { signIn } = useAuth()
  const [loadState, setLoadState] = useState<WorkspaceLoadState | null>(null)
  const [switchError, setSwitchError] = useState<{
    workspaceId: string
    message: string
  } | null>(null)
  const [switching, setSwitching] = useState<{
    workspaceId: string
    targetId: string
  } | null>(null)
  const switchInFlight = useRef(false)
  const generation = useRef(0)

  useEffect(() => {
    let active = true
    const requestGeneration = ++generation.current

    listWorkspaces()
      .then((result) => {
        if (active && generation.current === requestGeneration) {
          setLoadState({ workspaceId, status: 'loaded', workspaces: result })
        }
      })
      .catch((error: unknown) => {
        if (active && generation.current === requestGeneration) {
          setLoadState({
            workspaceId,
            status: 'error',
            message:
              error instanceof ApiError
                ? error.message
                : 'Could not switch workspace. Try again.',
          })
        }
      })

    return () => {
      active = false
      if (generation.current === requestGeneration) {
        generation.current += 1
      }
    }
  }, [workspaceId])

  const loadIsCurrent = loadState?.workspaceId === workspaceId
  const workspaces =
    loadIsCurrent && loadState.status === 'loaded' ? loadState.workspaces : []
  const loadError =
    loadIsCurrent && loadState.status === 'error' ? loadState.message : null
  const loading = !loadIsCurrent
  const switchingId =
    switching?.workspaceId === workspaceId ? switching.targetId : null
  const currentSwitchError =
    switchError?.workspaceId === workspaceId ? switchError.message : null

  async function handleSwitch(targetWorkspaceId: string) {
    if (switchInFlight.current || targetWorkspaceId === workspaceId) {
      return
    }

    switchInFlight.current = true
    const requestGeneration = generation.current
    setSwitching({ workspaceId, targetId: targetWorkspaceId })
    setSwitchError(null)

    try {
      const response = await switchWorkspace(targetWorkspaceId)
      if (generation.current !== requestGeneration) {
        return
      }
      if (!signIn(response)) {
        setSwitchError({
          workspaceId,
          message: 'The server sent a sign-in we could not use. Try again.',
        })
      }
    } catch (error: unknown) {
      if (generation.current === requestGeneration) {
        setSwitchError({
          workspaceId,
          message:
            error instanceof ApiError
              ? error.message
              : 'Could not load workspaces. Try again.',
        })
      }
    } finally {
      switchInFlight.current = false
      if (generation.current === requestGeneration) {
        setSwitching(null)
      }
    }
  }

  const currentWorkspace = workspaces.find(
    (workspace) => workspace.id === workspaceId,
  )

  return (
    <NavDropdown
      id="workspace-switcher"
      title={currentWorkspace?.name ?? 'Workspace'}
      align="end"
      className="workspace-switcher"
    >
      {loading && workspaces.length === 0 && (
        <NavDropdown.Item disabled>Loading workspaces...</NavDropdown.Item>
      )}
      {loadError && <NavDropdown.Item disabled>{loadError}</NavDropdown.Item>}
      {currentSwitchError && (
        <NavDropdown.Item disabled>{currentSwitchError}</NavDropdown.Item>
      )}
      {workspaces.map((workspace) => {
        const isCurrent = workspace.id === workspaceId
        return (
          <NavDropdown.Item
            key={workspace.id}
            active={isCurrent}
            disabled={isCurrent || switchingId !== null}
            onClick={(event) => {
              event.preventDefault()
              void handleSwitch(workspace.id)
            }}
          >
            {workspace.name}
            <small className="text-muted ms-2">
              {roleLabel(workspace.role)}
            </small>
          </NavDropdown.Item>
        )
      })}
    </NavDropdown>
  )
}

export default WorkspaceSwitcher
