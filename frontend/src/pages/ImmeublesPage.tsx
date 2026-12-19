import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import { useI18n } from '../i18n/I18nContext'
import { formatMoney } from '../format'
import type { ImmeubleSummary } from '../types'

export function ImmeublesPage() {
  const { t, lang } = useI18n()
  const [items, setItems] = useState<ImmeubleSummary[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api<ImmeubleSummary[]>('/api/immeubles')
      .then(setItems)
      .catch(() => setError(t('common.loadingError')))
  }, [t])

  return (
    <div className="stack">
      <div>
        <h1 className="page-title">{t('immeubles.title')}</h1>
        <p className="muted">{t('immeubles.subtitle')}</p>
      </div>
      {error ? <p className="error">{error}</p> : null}
      {!items && !error ? <p className="muted">{t('common.loading')}</p> : null}
      <div className="grid-cards">
        {items?.map((item) => (
          <article className="card building-card" key={item.id}>
            <div>
              <h2>{item.nom}</h2>
              <p className="muted">
                {item.adresse}, {item.ville}
              </p>
            </div>
            <div className="fact-row">
              <span>
                <strong>{item.lotsReels}</strong> {t('immeubles.lots')}
              </span>
              <span>
                <strong>{item.tantiemesReels}</strong> {t('immeubles.tantiemes')}
              </span>
              <span>
                <strong>{item.nbCoproprietaires}</strong> {t('immeubles.coproprietaires')}
              </span>
            </div>
            <div className="fact-row">
              <span className="badge badge-neutral">
                {item.ticketsOuverts} {t('immeubles.ticketsOuverts')}
              </span>
              <span className="badge badge-danger">
                {t('immeubles.creances')} : {formatMoney(item.creances, lang)}
              </span>
            </div>
            <Link className="btn btn-primary" to={`/immeubles/${item.id}`}>
              {t('immeubles.detail')}
            </Link>
          </article>
        ))}
      </div>
    </div>
  )
}
