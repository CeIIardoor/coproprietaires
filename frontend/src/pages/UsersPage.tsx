import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { ApiError, api } from '../api/client'
import { useI18n } from '../i18n/I18nContext'
import { ROLES, type AdminUser, type Role } from '../types'

export function UsersPage() {
  const { t } = useI18n()
  const [users, setUsers] = useState<AdminUser[]>([])
  const [error, setError] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)
  const [success, setSuccess] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const load = useCallback(() => {
    api<AdminUser[]>('/api/users')
      .then(setUsers)
      .catch(() => setError(t('common.loadingError')))
  }, [t])

  useEffect(load, [load])

  async function handleCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const data = new FormData(form)
    setFormError(null)
    setSuccess(null)
    setSubmitting(true)
    try {
      const created = await api<AdminUser>('/api/users', {
        method: 'POST',
        body: {
          fullName: data.get('fullName'),
          email: data.get('email'),
          phone: data.get('phone') || null,
          role: data.get('role') as Role,
          password: data.get('password'),
        },
      })
      setSuccess(t('users.created', { email: created.email }))
      form.reset()
      load()
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : t('common.loadingError'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="stack">
      <div>
        <h1 className="page-title">{t('users.title')}</h1>
        <p className="muted">{t('users.subtitle')}</p>
      </div>

      <section className="card">
        <h2>{t('users.newAccount')}</h2>
        <form className="form form-grid" onSubmit={handleCreate}>
          <label className="field">
            <span>{t('users.fullName')}</span>
            <input name="fullName" required placeholder="M. Ahmed Alaoui" />
          </label>
          <label className="field">
            <span>{t('users.email')}</span>
            <input name="email" type="email" required placeholder="alaoui@exemple.ma" />
          </label>
          <label className="field">
            <span>{t('users.phone')}</span>
            <input name="phone" placeholder="06 00 00 00 00" />
          </label>
          <label className="field">
            <span>{t('users.role')}</span>
            <select name="role" defaultValue="COPROPRIETAIRE">
              {ROLES.map((role) => (
                <option key={role} value={role}>
                  {t(`role.${role}`)}
                </option>
              ))}
            </select>
          </label>
          <label className="field">
            <span>{t('users.password')}</span>
            <input name="password" type="password" required minLength={8} placeholder={t('users.passwordPlaceholder')} />
          </label>
          <div className="field field-action">
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? t('users.creating') : t('users.create')}
            </button>
          </div>
        </form>
        {formError ? <p className="error">{formError}</p> : null}
        {success ? <p className="success">{success}</p> : null}
      </section>

      <section className="card">
        <h2>{t('users.existing')}</h2>
        {error ? (
          <p className="error">{error}</p>
        ) : (
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>{t('users.name')}</th>
                  <th>{t('users.email')}</th>
                  <th>{t('users.phone')}</th>
                  <th>{t('users.roleCol')}</th>
                </tr>
              </thead>
              <tbody>
                {users.map((user) => (
                  <tr key={user.id}>
                    <td>{user.fullName}</td>
                    <td>{user.email}</td>
                    <td>{user.phone ?? '-'}</td>
                    <td>
                      <span className={`badge badge-${user.role.toLowerCase()}`}>{t(`role.${user.role}`)}</span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  )
}
