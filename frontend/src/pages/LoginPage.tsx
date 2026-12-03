import { useRef, useState, type FormEvent } from 'react'
import { Alert, Button, Form } from 'react-bootstrap'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { ApiError } from '../api/ApiError'
import { login } from '../api/auth'
import { useAuth } from '../auth/AuthContext'
import { safeRedirectPath } from '../auth/token'

interface LoginLocationState {
  from: unknown
  sessionExpired: boolean
}

function readLoginLocationState(value: unknown): LoginLocationState {
  if (typeof value !== 'object' || value === null || Array.isArray(value)) {
    return { from: undefined, sessionExpired: false }
  }

  const state = value as Record<string, unknown>
  return {
    from: state.from,
    sessionExpired: state.sessionExpired === true,
  }
}

function LoginPage() {
  const { signIn } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const locationState = readLoginLocationState(location.state)
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [fieldErrors, setFieldErrors] = useState<
    Partial<Record<'email' | 'password', string>>
  >({})
  const [formError, setFormError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)
  const requestInFlight = useRef(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (requestInFlight.current) {
      return
    }

    requestInFlight.current = true
    setLoading(true)
    setFieldErrors({})
    setFormError(null)

    try {
      const response = await login({ email: email.trim(), password })
      if (!signIn(response)) {
        setFormError('The server sent a sign-in we could not use. Try again.')
        return
      }
      navigate(safeRedirectPath(locationState.from), { replace: true })
    } catch (error: unknown) {
      if (error instanceof ApiError) {
        const nextFieldErrors = {
          email: error.fieldErrors.email,
          password: error.fieldErrors.password,
        }
        setFieldErrors(nextFieldErrors)
        if (!nextFieldErrors.email && !nextFieldErrors.password) {
          setFormError(error.message)
        }
      } else {
        setFormError('Something went wrong. Try again.')
      }
    } finally {
      requestInFlight.current = false
      setLoading(false)
    }
  }

  return (
    <section className="wp-panel auth-panel">
      <h1>Sign in</h1>
      {locationState.sessionExpired && (
        <Alert variant="info">
          Your session expired. Sign in again.
        </Alert>
      )}
      {formError && <Alert variant="danger">{formError}</Alert>}
      <Form onSubmit={handleSubmit}>
        <Form.Group className="mb-3" controlId="login-email">
          <Form.Label>Email</Form.Label>
          <Form.Control
            type="email"
            name="email"
            autoComplete="email"
            maxLength={255}
            required
            value={email}
            isInvalid={Boolean(fieldErrors.email)}
            onChange={(event) => {
              setEmail(event.target.value)
              setFieldErrors((current) => ({ ...current, email: undefined }))
              setFormError(null)
            }}
          />
          <Form.Control.Feedback type="invalid">
            {fieldErrors.email}
          </Form.Control.Feedback>
        </Form.Group>
        <Form.Group className="mb-3" controlId="login-password">
          <Form.Label>Password</Form.Label>
          <Form.Control
            type="password"
            name="password"
            autoComplete="current-password"
            maxLength={72}
            required
            value={password}
            isInvalid={Boolean(fieldErrors.password)}
            onChange={(event) => {
              setPassword(event.target.value)
              setFieldErrors((current) => ({ ...current, password: undefined }))
              setFormError(null)
            }}
          />
          <Form.Control.Feedback type="invalid">
            {fieldErrors.password}
          </Form.Control.Feedback>
        </Form.Group>
        <Button type="submit" variant="primary" disabled={loading}>
          Sign in
        </Button>
      </Form>
      <p className="mt-3 mb-0">
        <Link to="/register">Create an account</Link>
      </p>
    </section>
  )
}

export default LoginPage
