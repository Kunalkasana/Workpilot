import { useRef, useState } from 'react'
import { Alert, Button } from 'react-bootstrap'
import { ApiError } from '../api/ApiError'
import { client } from '../api/client'

type CheckResult =
  | { type: 'unauthorized' }
  | { type: 'success'; status: number; data: string }
  | { type: 'api-error'; error: ApiError }
  | { type: 'unexpected-error' }

function HomePage() {
  const [loading, setLoading] = useState(false)
  const [result, setResult] = useState<CheckResult | null>(null)
  const requestInFlight = useRef(false)

  async function checkConnection() {
    if (requestInFlight.current) {
      return
    }

    requestInFlight.current = true
    setLoading(true)
    setResult(null)

    try {
      const response = await client.get<unknown>('/api/workspaces')
      setResult({
        type: 'success',
        status: response.status,
        data: JSON.stringify(response.data, null, 2) ?? 'No response data.',
      })
    } catch (error: unknown) {
      if (error instanceof ApiError) {
        setResult(
          error.status === 401
            ? { type: 'unauthorized' }
            : { type: 'api-error', error },
        )
      } else {
        setResult({ type: 'unexpected-error' })
      }
    } finally {
      requestInFlight.current = false
      setLoading(false)
    }
  }

  return (
    <>
      <h1>Home</h1>
      <p>Tickets and team conversations for your workspace.</p>
      {import.meta.env.DEV && (
        <section className="wp-panel developer-panel mt-4">
          <h2>Developer check: API connection</h2>
          <Button
            type="button"
            variant="primary"
            disabled={loading}
            onClick={checkConnection}
          >
            Check connection
          </Button>
          {result?.type === 'unauthorized' && (
            <Alert variant="success" className="mt-3 mb-0">
              Reached the API. It asked for a sign-in, which is expected before
              you log in.
            </Alert>
          )}
          {result?.type === 'success' && (
            <Alert variant="success" className="mt-3 mb-0">
              <div>Status: {result.status}</div>
              <pre className="mb-0 mt-2">{result.data}</pre>
            </Alert>
          )}
          {result?.type === 'api-error' && (
            <Alert variant="danger" className="mt-3 mb-0">
              {result.error.isNetworkError ? (
                result.error.message
              ) : (
                <>
                  <div>Status: {result.error.status}</div>
                  <div>Error: {result.error.error}</div>
                  <div>Message: {result.error.message}</div>
                  <div>Path: {result.error.path}</div>
                </>
              )}
            </Alert>
          )}
          {result?.type === 'unexpected-error' && (
            <Alert variant="danger" className="mt-3 mb-0">
              Something went wrong. Try again.
            </Alert>
          )}
        </section>
      )}
    </>
  )
}

export default HomePage
