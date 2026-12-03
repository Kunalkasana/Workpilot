import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react'
import { useNavigate } from 'react-router-dom'
import type { AuthResponse, Profile } from '../api/types'
import {
  clearSession,
  loadStoredUser,
  setSession,
  type StoredUser,
} from './tokenStorage'
import { isExpired, parseToken } from './token'

type AuthUser = StoredUser

interface AuthContextValue {
  user: AuthUser | null
  signIn: (response: AuthResponse) => boolean
  signOut: () => void
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined)

interface AuthProviderProps {
  children: ReactNode
}

export function AuthProvider({ children }: AuthProviderProps) {
  const navigate = useNavigate()
  const [user, setUser] = useState<AuthUser | null>(loadStoredUser)

  const signIn = useCallback((response: AuthResponse): boolean => {
    const profile: Profile = {
      userId: response.userId,
      fullName: response.fullName,
      email: response.email,
    }
    const claims = parseToken(response.accessToken)

    if (!claims || isExpired(claims, Date.now())) {
      clearSession()
      setUser(null)
      return false
    }

    if (!setSession(response.accessToken, profile)) {
      setUser(null)
      return false
    }

    setUser({
      profile,
      role: claims.role,
      workspaceId: claims.workspaceId,
    })
    return true
  }, [])

  const signOut = useCallback(() => {
    clearSession()
    setUser(null)
  }, [])

  const handleUnauthorized = useCallback(() => {
    setUser(null)
    navigate('/login', {
      replace: true,
      state: { sessionExpired: true },
    })
  }, [navigate])

  useEffect(() => {
    window.addEventListener('workpilot:unauthorized', handleUnauthorized)
    return () => {
      window.removeEventListener('workpilot:unauthorized', handleUnauthorized)
    }
  }, [handleUnauthorized])

  const value = useMemo(() => ({ user, signIn, signOut }), [user, signIn, signOut])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

// The provider and its context hook are intentionally colocated.
// eslint-disable-next-line react-refresh/only-export-components
export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext)
  if (!context) {
    throw new Error('useAuth must be used within AuthProvider.')
  }
  return context
}
