import { useRef, useState, type FormEvent } from 'react'
import { Alert, Button, Form } from 'react-bootstrap'
import { Link, useNavigate } from 'react-router-dom'
import { ApiError } from '../api/ApiError'
import { register } from '../api/auth'
import { useAuth } from '../auth/AuthContext'

function RegisterPage() {
  const { signIn } = useAuth()
  const navigate = useNavigate()
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [fieldErrors, setFieldErrors] = useState<
    Partial<Record<'fullName' | 'email' | 'password', string>>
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
      const response = await register({
        fullName,
        email: email.trim(),
        password,
      })
      if (!signIn(response)) {
        setFormError('The server sent a sign-in we could not use. Try again.')
        return
      }
      navigate('/tickets', { replace: true })
    } catch (error: unknown) {
      if (error instanceof ApiError) {
        const nextFieldErrors = {
          fullName: error.fieldErrors.fullName,
          email: error.fieldErrors.email,
          password: error.fieldErrors.password,
        }
        setFieldErrors(nextFieldErrors)
        if (
          !nextFieldErrors.fullName &&
          !nextFieldErrors.email &&
          !nextFieldErrors.password
        ) {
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
      <h1>Create your account</h1>
      {formError && <Alert variant="danger">{formError}</Alert>}
      <Form onSubmit={handleSubmit}>
        <Form.Group className="mb-3" controlId="register-full-name">
          <Form.Label>Full name</Form.Label>
          <Form.Control
            type="text"
            name="fullName"
            autoComplete="name"
            maxLength={100}
            required
            value={fullName}
            isInvalid={Boolean(fieldErrors.fullName)}
            onChange={(event) => {
              setFullName(event.target.value)
              setFieldErrors((current) => ({ ...current, fullName: undefined }))
              setFormError(null)
            }}
          />
          <Form.Control.Feedback type="invalid">
            {fieldErrors.fullName}
          </Form.Control.Feedback>
        </Form.Group>
        <Form.Group className="mb-3" controlId="register-email">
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
        <Form.Group className="mb-3" controlId="register-password">
          <Form.Label>Password</Form.Label>
          <Form.Control
            type="password"
            name="password"
            autoComplete="new-password"
            minLength={8}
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
          <Form.Text>8 to 72 characters</Form.Text>
          <Form.Control.Feedback type="invalid">
            {fieldErrors.password}
          </Form.Control.Feedback>
        </Form.Group>
        <Button type="submit" variant="primary" disabled={loading}>
          Create account
        </Button>
      </Form>
      <p className="mt-3 mb-0">
        <Link to="/login">Already registered? Sign in</Link>
      </p>
    </section>
  )
}

export default RegisterPage
