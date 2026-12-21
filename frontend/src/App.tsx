import { useEffect, useState } from 'react'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { ApiError, api } from './api/client'
import { AuthProvider } from './auth/AuthContext'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { LanguageSwitch } from './components/LanguageSwitch'
import { Layout } from './components/Layout'
import { useI18n } from './i18n/I18nContext'
import { DashboardPage } from './pages/DashboardPage'
import { DocumentsPage } from './pages/DocumentsPage'
import { FinancesPage } from './pages/FinancesPage'
import { ImmeubleDetailPage } from './pages/ImmeubleDetailPage'
import { ImmeublesPage } from './pages/ImmeublesPage'
import { LoginPage } from './pages/LoginPage'
import { TicketsPage } from './pages/TicketsPage'
import { UsersPage } from './pages/UsersPage'
import { TenantProvider } from './tenant/TenantContext'
import type { PublicImmeuble, TenantInfo } from './types'

type LoadState =
  | { status: 'loading' }
  | { status: 'error' }
  | { status: 'notFound' }
  | { status: 'apex'; immeubles: PublicImmeuble[] }
  | { status: 'tenant'; tenant: TenantInfo }

function apexUrl(): string {
  const { protocol, hostname, port } = window.location
  const parts = hostname.split('.')
  const base = parts.length > 1 ? parts.slice(1).join('.') : hostname
  return `${protocol}//${base}${port ? `:${port}` : ''}`
}

function ApexPage({ immeubles }: { immeubles: PublicImmeuble[] }) {
  const { t } = useI18n()
  const { protocol, host } = window.location
  return (
    <div className="login-page">
      <div className="login-card">
        <div className="login-top">
          <div className="brand">
            <span className="brand-mark">C</span>
            <div>
              <h1>{t('app.name')}</h1>
              <p className="muted">{t('apex.subtitle')}</p>
            </div>
          </div>
          <LanguageSwitch />
        </div>
        {immeubles.length === 0 ? (
          <p className="muted">{t('apex.noBuildings')}</p>
        ) : (
          <ul className="building-list">
            {immeubles.map((item) => (
              <li key={item.slug}>
                <div>
                  <strong>{item.nom}</strong>
                  <div className="muted small">{item.ville}</div>
                </div>
                <a className="btn btn-primary" href={`${protocol}//${item.slug}.${host}`}>
                  {t('apex.open')}
                </a>
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  )
}

function NotFoundPage() {
  const { t } = useI18n()
  return (
    <div className="login-page">
      <div className="login-card">
        <div className="login-top">
          <div className="brand">
            <span className="brand-mark">C</span>
            <div>
              <h1>{t('tenant.notFound')}</h1>
              <p className="muted">{t('tenant.notFoundHint')}</p>
            </div>
          </div>
          <LanguageSwitch />
        </div>
        <a className="btn btn-ghost" href={apexUrl()}>
          {t('tenant.backToList')}
        </a>
      </div>
    </div>
  )
}

function TenantApp({ tenant }: { tenant: TenantInfo }) {
  return (
    <TenantProvider tenant={tenant}>
      <BrowserRouter>
        <AuthProvider>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route element={<ProtectedRoute />}>
              <Route element={<Layout />}>
                <Route path="/" element={<DashboardPage />} />
                <Route path="/immeubles" element={<ImmeublesPage />} />
                <Route path="/immeubles/:id" element={<ImmeubleDetailPage />} />
                <Route path="/tickets" element={<TicketsPage />} />
                <Route path="/documents" element={<DocumentsPage />} />
                <Route element={<ProtectedRoute roles={['SYNDIC']} />}>
                  <Route path="/finances" element={<FinancesPage />} />
                  <Route path="/utilisateurs" element={<UsersPage />} />
                </Route>
              </Route>
            </Route>
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </AuthProvider>
      </BrowserRouter>
    </TenantProvider>
  )
}

export default function App() {
  const { t } = useI18n()
  const [state, setState] = useState<LoadState>({ status: 'loading' })

  useEffect(() => {
    let active = true
    api<TenantInfo>('/api/public/tenant')
      .then(async (tenant) => {
        if (!active) {
          return
        }
        if (tenant.apex) {
          const immeubles = await api<PublicImmeuble[]>('/api/public/immeubles').catch(() => [])
          if (active) {
            setState({ status: 'apex', immeubles })
          }
          return
        }
        setState({ status: 'tenant', tenant })
      })
      .catch((err: unknown) => {
        if (!active) {
          return
        }
        if (err instanceof ApiError && err.status === 404) {
          setState({ status: 'notFound' })
        } else {
          setState({ status: 'error' })
        }
      })
    return () => {
      active = false
    }
  }, [])

  if (state.status === 'loading') {
    return <div className="page-loader">{t('common.loading')}</div>
  }
  if (state.status === 'error') {
    return <div className="page-loader error">{t('common.errorNetwork')}</div>
  }
  if (state.status === 'notFound') {
    return <NotFoundPage />
  }
  if (state.status === 'apex') {
    return <ApexPage immeubles={state.immeubles} />
  }
  return <TenantApp tenant={state.tenant} />
}
