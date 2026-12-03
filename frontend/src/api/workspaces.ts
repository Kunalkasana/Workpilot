import { client } from './client'
import type { AuthResponse, Member, Workspace } from './types'
import type { Role } from '../auth/token'

export async function listWorkspaces(): Promise<Workspace[]> {
  const response = await client.get<Workspace[]>('/api/workspaces')
  return response.data
}

export async function switchWorkspace(id: string): Promise<AuthResponse> {
  const response = await client.post<AuthResponse>(
    `/api/workspaces/${encodeURIComponent(id)}/switch`,
  )
  return response.data
}

export async function listMembers(workspaceId: string): Promise<Member[]> {
  const response = await client.get<Member[]>(
    `/api/workspaces/${encodeURIComponent(workspaceId)}/members`,
  )
  return response.data
}

export async function addMember(
  workspaceId: string,
  body: { email: string; role: Role },
): Promise<Member> {
  const response = await client.post<Member>(
    `/api/workspaces/${encodeURIComponent(workspaceId)}/members`,
    body,
  )
  return response.data
}

export async function changeMemberRole(
  workspaceId: string,
  userId: string,
  role: Role,
): Promise<Member> {
  const response = await client.patch<Member>(
    `/api/workspaces/${encodeURIComponent(workspaceId)}/members/${encodeURIComponent(userId)}`,
    { role },
  )
  return response.data
}
