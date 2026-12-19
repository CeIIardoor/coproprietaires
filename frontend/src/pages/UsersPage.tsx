import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { ApiError, api } from '../api/client'
import { ROLE_LABELS, type AdminUser, type Role } from '../types'

const ROLES: Role[] = ['SYNDIC', 'COPROPRIETAIRE', 'PRESTATAIRE']

export function UsersPage() {
  const [users, setUsers] = useState<AdminUser[]>([])
  const [error, setError] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)
  const [success, setSuccess] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const load = useCallback(() => {
    api<AdminUser[]>('/api/users')
      .then(setUsers)
      .catch((err: unknown) => setError(err instanceof ApiError ? err.message : 'Chargement impossible'))
  }, [])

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
          role: data.get('role'),
          password: data.get('password'),
        },
      })
      setSuccess(`Compte cree pour ${created.email}`)
      form.reset()
      load()
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Creation impossible')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="stack">
      <div>
        <h1 className="page-title">Utilisateurs</h1>
        <p className="muted">Gestion des comptes et des roles. Reserve au syndic.</p>
      </div>

      <section className="card">
        <h2>Nouveau compte</h2>
        <form className="form form-grid" onSubmit={handleCreate}>
          <label className="field">
            <span>Nom complet</span>
            <input name="fullName" required placeholder="M. Ahmed Alaoui" />
          </label>
          <label className="field">
            <span>Email</span>
            <input name="email" type="email" required placeholder="alaoui@exemple.ma" />
          </label>
          <label className="field">
            <span>Telephone</span>
            <input name="phone" placeholder="06 00 00 00 00" />
          </label>
          <label className="field">
            <span>Role</span>
            <select name="role" defaultValue="COPROPRIETAIRE">
              {ROLES.map((role) => (
                <option key={role} value={role}>
                  {ROLE_LABELS[role]}
                </option>
              ))}
            </select>
          </label>
          <label className="field">
            <span>Mot de passe</span>
            <input name="password" type="password" required minLength={8} placeholder="8 caracteres minimum" />
          </label>
          <div className="field field-action">
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? 'Creation...' : 'Creer le compte'}
            </button>
          </div>
        </form>
        {formError ? <p className="error">{formError}</p> : null}
        {success ? <p className="success">{success}</p> : null}
      </section>

      <section className="card">
        <h2>Comptes existants</h2>
        {error ? (
          <p className="error">{error}</p>
        ) : (
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>Nom</th>
                  <th>Email</th>
                  <th>Telephone</th>
                  <th>Role</th>
                </tr>
              </thead>
              <tbody>
                {users.map((user) => (
                  <tr key={user.id}>
                    <td>{user.fullName}</td>
                    <td>{user.email}</td>
                    <td>{user.phone ?? '-'}</td>
                    <td>
                      <span className={`badge badge-${user.role.toLowerCase()}`}>{ROLE_LABELS[user.role]}</span>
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
