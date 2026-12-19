import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError, api } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { useI18n } from '../i18n/I18nContext'
import { formatMoney } from '../format'
import type { DashboardResponse } from '../types'

const STAT_KEYS: Record<string, string[]> = {
  SYNDIC: ['immeubles', 'lots', 'coproprietaires', 'tresorerie', 'creances', 'tauxRecouvrement', 'ticketsOuverts', 'ticketsUrgents'],
  COPROPRIETAIRE: ['lots', 'immeubles', 'soldeDu', 'ticketsOuverts'],
  PRESTATAIRE: ['ticketsAssignes', 'enCours', 'enAttente', 'urgents', 'resolus'],
}

const MONEY_KEYS = new Set(['tresorerie', 'creances', 'soldeDu'])

export function DashboardPage() {
  const { user } = useAuth()
  const { t, lang } = useI18n()
  const [data, setData] = useState<DashboardResponse | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api<DashboardResponse>('/api/dashboard')
      .then(setData)
      .catch((err: unknown) => {
        setError(err instanceof ApiError && err.status === 0 ? t('common.errorNetwork') : t('common.loadingError'))
      })
  }, [t])

  if (error) {
    return <p className="error">{error}</p>
  }
  if (!data || !user) {
    return <p className="muted">{t('common.loading')}</p>
  }

  const keys = STAT_KEYS[data.role] ?? Object.keys(data.stats)
  const showAlerts = data.role === 'SYNDIC' && ((data.stats.lignesEnRetard ?? 0) > 0 || (data.stats.ticketsUrgents ?? 0) > 0)

  function display(key: string): string {
    const value = data?.stats[key] ?? 0
    if (MONEY_KEYS.has(key)) {
      return formatMoney(value, lang)
    }
    if (key === 'tauxRecouvrement') {
      return `${value} %`
    }
    return String(value)
  }

  return (
    <div className="stack">
      <div>
        <h1 className="page-title">{t('dashboard.greeting', { name: data.name })}</h1>
        <p className="muted">{t(`dashboard.roleMessage.${data.role}`)}</p>
      </div>

      <section className="cards">
        {keys.map((key) => (
          <div className="card stat" key={key}>
            <span className={`stat-value${MONEY_KEYS.has(key) && (data.stats[key] ?? 0) < 0 ? ' negative' : ''}`}>
              {display(key)}
            </span>
            <span className="stat-label">{t(`dashboard.${key}`)}</span>
          </div>
        ))}
      </section>

      {showAlerts ? (
        <section className="card">
          <h2>{t('dashboard.alerts')}</h2>
          <ul className="alert-list">
            {(data.stats.lignesEnRetard ?? 0) > 0 ? (
              <li className="alert alert-warn">{t('dashboard.alert.retard', { count: data.stats.lignesEnRetard })}</li>
            ) : null}
            {(data.stats.ticketsUrgents ?? 0) > 0 ? (
              <li className="alert alert-danger">{t('dashboard.alert.urgent', { count: data.stats.ticketsUrgents })}</li>
            ) : null}
          </ul>
        </section>
      ) : null}

      <section className="card">
        <h2>{t('dashboard.quick')}</h2>
        <div className="quick-actions">
          {data.role === 'SYNDIC' ? (
            <Link className="btn btn-primary" to="/finances">
              {t('dashboard.goFinances')}
            </Link>
          ) : null}
          {data.role !== 'PRESTATAIRE' ? (
            <Link className="btn btn-ghost" to="/tickets">
              {t('dashboard.goNewTicket')}
            </Link>
          ) : null}
          <Link className="btn btn-ghost" to="/tickets">
            {t('dashboard.goTickets')}
          </Link>
        </div>
      </section>
    </div>
  )
}
