import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { ROLE_LABELS } from '../types'

export function Layout() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()

  if (!user) {
    return null
  }

  function handleLogout() {
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className="shell">
      <aside className="sidebar">
        <div className="brand brand-light">
          <span className="brand-mark">C</span>
          <span className="brand-name">Copro</span>
        </div>
        <nav className="nav">
          <NavLink to="/" end className={({ isActive }) => (isActive ? 'nav-link active' : 'nav-link')}>
            Tableau de bord
          </NavLink>
          {user.role === 'SYNDIC' ? (
            <NavLink
              to="/utilisateurs"
              className={({ isActive }) => (isActive ? 'nav-link active' : 'nav-link')}
            >
              Utilisateurs
            </NavLink>
          ) : null}
          <span className="nav-link disabled" title="Lot 1">
            Immeubles
          </span>
          <span className="nav-link disabled" title="Lot 2">
            Finances
          </span>
          <span className="nav-link disabled" title="Lot 4">
            Tickets
          </span>
        </nav>
        <p className="sidebar-foot muted-light">Lot 0 - squelette</p>
      </aside>

      <div className="main">
        <header className="topbar">
          <div>
            <strong>{user.fullName}</strong>
            <span className="muted"> {user.email}</span>
          </div>
          <div className="topbar-actions">
            <span className={`badge badge-${user.role.toLowerCase()}`}>{ROLE_LABELS[user.role]}</span>
            <button type="button" className="btn btn-ghost" onClick={handleLogout}>
              Se deconnecter
            </button>
          </div>
        </header>
        <main className="content">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
