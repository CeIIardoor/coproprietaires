import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { BrowserRouter, Navigate, Route, Routes, useNavigate } from 'react-router-dom'
import { ApiError, api } from '../api/client'
import { AuthProvider, useAuth } from '../auth/AuthContext'
import { ProtectedRoute } from '../auth/ProtectedRoute'
import { LanguageSwitch } from '../components/LanguageSwitch'
import { useI18n } from '../i18n/I18nContext'
import type { AdminBuilding, CreatedBuilding, DemandeAbonnement, User } from '../types'

function adminBaseHost(): string {
  return window.location.hostname.replace(/^admin\./, '')
}

function subdomainUrl(slug: string): string {
  const { protocol, port } = window.location
  return `${protocol}//${slug}.${adminBaseHost()}${port ? `:${port}` : ''}`
}

function AdminLoginPage() {
  const { user, loading, login } = useAuth()
  const { t } = useI18n()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  if (!loading && user && user.role === 'ADMIN') {
    return <Navigate to="/" replace />
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)
    setSubmitting(true)
    try {
      await login(email, password)
    } catch (err) {
      if (err instanceof ApiError && err.status === 403) {
        setError(t('admin.login.notAdmin'))
      } else if (err instanceof ApiError && err.status === 401) {
        setError(t('admin.login.error'))
      } else if (err instanceof ApiError && err.status === 0) {
        setError(t('common.errorNetwork'))
      } else {
        setError(t('common.loadingError'))
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="login-page">
      <div className="login-card">
        <div className="login-top">
          <div className="brand">
            <span className="brand-mark">C</span>
            <div>
              <h1>{t('admin.title')}</h1>
              <p className="muted">{t('admin.subtitle')}</p>
            </div>
          </div>
          <LanguageSwitch />
        </div>
        <form onSubmit={handleSubmit} className="form">
          <label className="field">
            <span>{t('admin.login.email')}</span>
            <input
              type="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              autoComplete="username"
              required
            />
          </label>
          <label className="field">
            <span>{t('login.password')}</span>
            <input
              type="password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              autoComplete="current-password"
              required
            />
          </label>
          {error ? <p className="error">{error}</p> : null}
          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? t('login.submitting') : t('admin.login.submit')}
          </button>
        </form>
      </div>
    </div>
  )
}

function AdminDashboard({ user }: { user: User }) {
  const { logout } = useAuth()
  const { t } = useI18n()
  const navigate = useNavigate()
  const [buildings, setBuildings] = useState<AdminBuilding[]>([])
  const [demandes, setDemandes] = useState<DemandeAbonnement[]>([])
  const [loadError, setLoadError] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)
  const [created, setCreated] = useState<CreatedBuilding | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const load = useCallback(() => {
    setLoadError(null)
    Promise.all([api<AdminBuilding[]>('/api/admin/immeubles'), api<DemandeAbonnement[]>('/api/admin/demandes')])
      .then(([buildingList, demandeList]) => {
        setBuildings(buildingList)
        setDemandes(demandeList)
      })
      .catch(() => setLoadError(t('common.loadingError')))
  }, [t])

  useEffect(load, [load])

  function handleLogout() {
    logout()
    navigate('/login', { replace: true })
  }

  async function handleCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const data = new FormData(form)
    setFormError(null)
    setCreated(null)
    setSubmitting(true)
    try {
      const building = await api<CreatedBuilding>('/api/admin/immeubles', {
        method: 'POST',
        body: {
          nom: data.get('nom'),
          adresse: data.get('adresse'),
          ville: data.get('ville'),
          slug: data.get('slug'),
          syndicFullName: data.get('syndicFullName'),
          syndicEmail: data.get('syndicEmail'),
          syndicPhone: data.get('syndicPhone') || null,
          syndicPassword: data.get('syndicPassword'),
        },
      })
      form.reset()
      setCreated(building)
      load()
    } catch (err) {
      setFormError(err instanceof ApiError && err.status !== 0 ? err.message : t('common.loadingError'))
    } finally {
      setSubmitting(false)
    }
  }

  async function handleTraiter(id: string) {
    try {
      const updated = await api<DemandeAbonnement>(`/api/admin/demandes/${id}/traiter`, { method: 'POST' })
      setDemandes((items) => items.map((item) => (item.id === id ? updated : item)))
    } catch {
      setLoadError(t('common.loadingError'))
    }
  }

  return (
    <div className="admin-page">
      <header className="topbar admin-topbar">
        <div className="brand landing-brand">
          <span className="brand-mark">C</span>
          <span className="brand-name">{t('admin.title')}</span>
        </div>
        <div className="topbar-actions">
          <LanguageSwitch />
          <span className="muted topbar-email">{user.email}</span>
          <button type="button" className="btn btn-ghost" onClick={handleLogout}>
            {t('admin.logout')}
          </button>
        </div>
      </header>

      <main className="admin-wrap stack">
        <div>
          <h1 className="page-title">{t('admin.title')}</h1>
          <p className="muted">{t('admin.subtitle')}</p>
        </div>

        {loadError ? <p className="error">{loadError}</p> : null}

        <section className="card">
          <h2>{t('admin.newBuilding')}</h2>
          <form className="form" onSubmit={handleCreate}>
            <div className="field-row">
              <label className="field">
                <span>{t('admin.name')}</span>
                <input name="nom" required maxLength={150} placeholder="Residence Atlas" />
              </label>
              <label className="field">
                <span>{t('admin.city')}</span>
                <input name="ville" required maxLength={100} placeholder="Casablanca" />
              </label>
            </div>
            <label className="field">
              <span>{t('admin.address')}</span>
              <input name="adresse" required maxLength={255} placeholder="12 rue des Ecoles" />
            </label>
            <label className="field">
              <span>{t('admin.slug')}</span>
              <input name="slug" required maxLength={63} pattern="[a-z0-9]([a-z0-9-]*[a-z0-9])?" placeholder="atlas" />
              <span className="muted small">{t('admin.slugHint')}</span>
            </label>
            <div className="field-row">
              <label className="field">
                <span>{t('admin.syndicName')}</span>
                <input name="syndicFullName" required maxLength={255} placeholder="M. Ahmed Alaoui" />
              </label>
              <label className="field">
                <span>{t('admin.syndicPhone')}</span>
                <input name="syndicPhone" maxLength={30} placeholder="06 00 00 00 00" />
              </label>
            </div>
            <div className="field-row">
              <label className="field">
                <span>{t('admin.syndicEmail')}</span>
                <input name="syndicEmail" type="email" required maxLength={255} placeholder="syndic@agence.ma" />
              </label>
              <label className="field">
                <span>{t('admin.syndicPassword')}</span>
                <input
                  name="syndicPassword"
                  type="password"
                  required
                  minLength={8}
                  placeholder={t('admin.syndicPasswordHint')}
                />
              </label>
            </div>
            {formError ? <p className="error">{formError}</p> : null}
            <div>
              <button type="submit" className="btn btn-primary" disabled={submitting}>
                {submitting ? t('admin.creating') : t('admin.create')}
              </button>
            </div>
          </form>
          {created ? (
            <div className={`admin-created ${created.certOk ? 'success' : 'error'}`}>
              <p>{t('admin.created', { nom: created.nom, slug: created.slug })}</p>
              <p>
                <a href={subdomainUrl(created.slug)} target="_blank" rel="noreferrer">
                  {subdomainUrl(created.slug)}
                </a>
              </p>
              <p>
                {created.certOk
                  ? t('admin.certOk')
                  : t('admin.certFailed', { message: created.certMessage ?? '' })}
              </p>
              {!created.certOk ? (
                <>
                  <p className="small">{t('admin.certHint')}</p>
                  <code className="admin-command">{created.certCommand}</code>
                </>
              ) : null}
            </div>
          ) : null}
        </section>

        <section className="card">
          <h2>{t('admin.buildings')}</h2>
          {buildings.length === 0 ? (
            <p className="muted">{t('admin.buildingsEmpty')}</p>
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>{t('admin.colBuilding')}</th>
                    <th>{t('admin.colSlug')}</th>
                    <th>{t('admin.colCity')}</th>
                    <th>{t('admin.colSyndics')}</th>
                    <th>{t('admin.colLots')}</th>
                    <th>{t('admin.colCreated')}</th>
                  </tr>
                </thead>
                <tbody>
                  {buildings.map((building) => (
                    <tr key={building.id}>
                      <td>{building.nom}</td>
                      <td>
                        <a href={subdomainUrl(building.slug)} target="_blank" rel="noreferrer">
                          {building.slug}
                        </a>
                      </td>
                      <td>{building.ville}</td>
                      <td>{building.syndics ?? '-'}</td>
                      <td>{building.nbLots}</td>
                      <td>{new Date(building.createdAt).toLocaleDateString()}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section className="card">
          <h2>{t('admin.demandes')}</h2>
          {demandes.length === 0 ? (
            <p className="muted">{t('admin.demandesEmpty')}</p>
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>{t('admin.colAgence')}</th>
                    <th>{t('admin.colContact')}</th>
                    <th>{t('admin.colEmail')}</th>
                    <th>{t('admin.colPhone')}</th>
                    <th>{t('admin.colMessage')}</th>
                    <th>{t('admin.colDate')}</th>
                    <th>{t('admin.colStatut')}</th>
                  </tr>
                </thead>
                <tbody>
                  {demandes.map((demande) => (
                    <tr key={demande.id}>
                      <td>{demande.agence}</td>
                      <td>{demande.contactNom}</td>
                      <td>{demande.email}</td>
                      <td>{demande.telephone ?? '-'}</td>
                      <td>{demande.message ?? '-'}</td>
                      <td>{new Date(demande.createdAt).toLocaleDateString()}</td>
                      <td>
                        <div className="row-actions">
                          <span
                            className={`badge ${demande.statut === 'NOUVELLE' ? 'badge-warn' : 'badge-success'}`}
                          >
                            {t(`admin.statut.${demande.statut}`)}
                          </span>
                          {demande.statut === 'NOUVELLE' ? (
                            <button type="button" className="btn btn-ghost btn-small" onClick={() => handleTraiter(demande.id)}>
                              {t('admin.markDone')}
                            </button>
                          ) : null}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </main>
    </div>
  )
}

function AdminPage() {
  const { user, loading } = useAuth()
  const { t } = useI18n()
  if (loading) {
    return <div className="page-loader">{t('common.loading')}</div>
  }
  if (!user || user.role !== 'ADMIN') {
    return <AdminLoginPage />
  }
  return <AdminDashboard user={user} />
}

export function AdminApp() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <Routes>
          <Route path="/login" element={<AdminLoginPage />} />
          <Route element={<ProtectedRoute />}>
            <Route path="/" element={<AdminPage />} />
          </Route>
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </AuthProvider>
    </BrowserRouter>
  )
}
