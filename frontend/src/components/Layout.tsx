import { useEffect, useState } from 'react'
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { useI18n } from '../i18n/I18nContext'
import { useTenant } from '../tenant/TenantContext'
import { LanguageSwitch } from './LanguageSwitch'
import type { Role } from '../types'

interface NavItem {
  to: string
  key: string
  roles?: Role[]
  end?: boolean
}

const NAV_ITEMS: NavItem[] = [
  { to: '/', key: 'nav.dashboard', end: true },
  { to: '/immeubles', key: 'nav.immeubles' },
  { to: '/finances', key: 'nav.finances', roles: ['SYNDIC'] },
  { to: '/tickets', key: 'nav.tickets' },
  { to: '/documents', key: 'nav.documents' },
  { to: '/utilisateurs', key: 'nav.users', roles: ['SYNDIC'] },
]

export function Layout() {
  const { user, logout } = useAuth()
  const tenant = useTenant()
  const { t } = useI18n()
  const navigate = useNavigate()
  const location = useLocation()
  const [menuOpen, setMenuOpen] = useState(false)

  useEffect(() => {
    setMenuOpen(false)
  }, [location.pathname])

  if (!user) {
    return null
  }

  function handleLogout() {
    logout()
    navigate('/login', { replace: true })
  }

  const items = NAV_ITEMS.filter((item) => !item.roles || item.roles.includes(user.role))

  return (
    <div className="shell">
      {menuOpen ? <div className="sidebar-backdrop" onClick={() => setMenuOpen(false)} role="presentation" /> : null}
      <aside className={`sidebar${menuOpen ? ' open' : ''}`}>
        <div className="brand brand-light">
          <span className="brand-mark">C</span>
          <span className="brand-name" title={tenant.nom ?? undefined}>
            {tenant.nom}
          </span>
        </div>
        <nav className="nav">
          {items.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) => (isActive ? 'nav-link active' : 'nav-link')}
            >
              {t(item.key)}
            </NavLink>
          ))}
        </nav>
        <p className="sidebar-foot muted-light">{t('nav.footer')}</p>
      </aside>

      <div className="main">
        <header className="topbar">
          <button
            type="button"
            className="hamburger"
            onClick={() => setMenuOpen((open) => !open)}
            aria-label={t('nav.menu')}
            aria-expanded={menuOpen}
          >
            <span />
            <span />
            <span />
          </button>
          <div className="topbar-user">
            <strong>{user.fullName}</strong>
            <span className="muted topbar-email">{user.email}</span>
          </div>
          <div className="topbar-actions">
            <LanguageSwitch />
            <span className={`badge badge-${user.role.toLowerCase()}`}>{t(`role.${user.role}`)}</span>
            <button type="button" className="btn btn-ghost" onClick={handleLogout}>
              {t('common.logout')}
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
