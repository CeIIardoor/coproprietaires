import { useState, type FormEvent } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router-dom'
import { ApiError } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { useI18n } from '../i18n/I18nContext'
import { LanguageSwitch } from '../components/LanguageSwitch'
import { useTenant } from '../tenant/TenantContext'

export function LoginPage() {
  const { user, loading, login } = useAuth()
  const { t } = useI18n()
  const tenant = useTenant()
  const navigate = useNavigate()
  const location = useLocation()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const from = (location.state as { from?: string } | null)?.from ?? '/'

  if (!loading && user) {
    return <Navigate to="/" replace />
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)
    setSubmitting(true)
    try {
      await login(email, password)
      navigate(from, { replace: true })
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        setError(t('login.error'))
      } else if (err instanceof ApiError && err.status === 403) {
        setError(t('login.wrongBuilding'))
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
              <h1>{tenant.nom}</h1>
              <p className="muted">{t('app.tagline')}</p>
            </div>
          </div>
          <LanguageSwitch />
        </div>

        <form onSubmit={handleSubmit} className="form">
          <label className="field">
            <span>{t('login.email')}</span>
            <input
              type="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              placeholder="vous@exemple.ma"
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
              placeholder="********"
              autoComplete="current-password"
              required
            />
          </label>
          {error ? <p className="error">{error}</p> : null}
          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? t('login.submitting') : t('login.submit')}
          </button>
        </form>

        {tenant.demoAccounts.length > 0 ? (
          <div className="demo-accounts">
            <p className="muted">{t('login.demoTitle')}</p>
            <ul>
              {tenant.demoAccounts.map((account) => (
                <li key={account}>
                  <button
                    type="button"
                    className="link"
                    onClick={() => {
                      setEmail(account)
                      if (tenant.demoPassword) {
                        setPassword(tenant.demoPassword)
                      }
                    }}
                  >
                    {account}
                  </button>
                </li>
              ))}
            </ul>
          </div>
        ) : null}
      </div>
    </div>
  )
}
