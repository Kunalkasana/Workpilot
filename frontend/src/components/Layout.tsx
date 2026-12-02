import { Button, Container, Nav, Navbar } from 'react-bootstrap'
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import type { Role } from '../auth/token'

const roleLabels: Record<Role, string> = {
  OWNER: 'Owner',
  ADMIN: 'Admin',
  AGENT: 'Agent',
  CUSTOMER: 'Customer',
}

function Layout() {
  const { user, signOut } = useAuth()
  const navigate = useNavigate()

  function handleSignOut() {
    signOut()
    navigate('/login', { replace: true })
  }

  return (
    <>
      <Navbar expand="lg" variant="dark">
        <Container className="app-container">
          <Navbar.Brand as={Link} to="/">
            WorkPilot
          </Navbar.Brand>
          <Navbar.Toggle aria-controls="primary-navigation" />
          <Navbar.Collapse id="primary-navigation">
            <Nav className="me-auto">
              <Nav.Link as={NavLink} to="/" end>
                Home
              </Nav.Link>
              {user ? (
                <Nav.Link as={NavLink} to="/tickets">
                  Tickets
                </Nav.Link>
              ) : (
                <>
                  <Nav.Link as={NavLink} to="/login">
                    Login
                  </Nav.Link>
                  <Nav.Link as={NavLink} to="/register">
                    Register
                  </Nav.Link>
                </>
              )}
            </Nav>
            {user && (
              <>
                <Navbar.Text className="me-lg-3">
                  {user.profile.fullName}{' '}
                  <span className="text-white-50">
                    {roleLabels[user.role]}
                  </span>
                </Navbar.Text>
                <Button
                  type="button"
                  variant="outline-light"
                  size="sm"
                  onClick={handleSignOut}
                >
                  Sign out
                </Button>
              </>
            )}
          </Navbar.Collapse>
        </Container>
      </Navbar>
      <Container as="main" className="app-container py-4">
        <Outlet />
      </Container>
    </>
  )
}

export default Layout
