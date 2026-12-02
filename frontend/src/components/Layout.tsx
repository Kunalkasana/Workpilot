import { Container, Nav, Navbar } from 'react-bootstrap'
import { Link, NavLink, Outlet } from 'react-router-dom'

function Layout() {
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
              <Nav.Link as={NavLink} to="/tickets">
                Tickets
              </Nav.Link>
            </Nav>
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
