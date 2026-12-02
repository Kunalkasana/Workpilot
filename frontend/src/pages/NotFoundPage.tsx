import { Link } from 'react-router-dom'

function NotFoundPage() {
  return (
    <>
      <h1>Page not found</h1>
      <p>
        Check the address, or go back to <Link to="/">Home</Link>.
      </p>
    </>
  )
}

export default NotFoundPage
