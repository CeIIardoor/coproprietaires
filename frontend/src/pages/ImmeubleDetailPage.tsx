import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api, buildQuery } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { useI18n } from '../i18n/I18nContext'
import { formatDate } from '../format'
import type { DocumentView, ImmeubleDetail } from '../types'

export function ImmeubleDetailPage() {
  const { id } = useParams()
  const { user } = useAuth()
  const { t, lang } = useI18n()
  const [immeuble, setImmeuble] = useState<ImmeubleDetail | null>(null)
  const [documents, setDocuments] = useState<DocumentView[]>([])
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!id) {
      return
    }
    api<ImmeubleDetail>(`/api/immeubles/${id}`)
      .then(setImmeuble)
      .catch(() => setError(t('immeubles.notFound')))
    api<DocumentView[]>(`/api/documents${buildQuery({ immeubleId: id })}`)
      .then(setDocuments)
      .catch(() => setDocuments([]))
  }, [id, t])

  if (error) {
    return (
      <div className="stack">
        <p className="error">{error}</p>
        <Link className="btn btn-ghost" to="/immeubles">
          {t('common.back')}
        </Link>
      </div>
    )
  }
  if (!immeuble) {
    return <p className="muted">{t('common.loading')}</p>
  }

  return (
    <div className="stack">
      <div>
        <Link className="link back-link" to="/immeubles">
          ← {t('common.back')}
        </Link>
        <h1 className="page-title">{immeuble.nom}</h1>
        <p className="muted">
          {immeuble.adresse}, {immeuble.ville} - {immeuble.lots.length} {t('immeubles.lots')} -{' '}
          {immeuble.tantiemesReels} {t('immeubles.tantiemes')}
        </p>
      </div>

      {user?.role === 'SYNDIC' ? (
        <div className="quick-actions">
          <Link className="btn btn-primary" to={`/finances?immeubleId=${immeuble.id}`}>
            {t('immeubles.viewFinances')}
          </Link>
          <Link className="btn btn-ghost" to="/tickets">
            {t('immeubles.viewTickets')}
          </Link>
        </div>
      ) : null}

      <section className="card">
        <h2>{t('immeubles.lotsList')}</h2>
        <div className="table-wrap">
          <table className="table">
            <thead>
              <tr>
                <th>{t('immeubles.lot')}</th>
                <th>{t('immeubles.type')}</th>
                <th>{t('immeubles.etage')}</th>
                <th>{t('immeubles.superficie')}</th>
                <th>{t('immeubles.tantiemesShort')}</th>
                <th>{t('immeubles.owner')}</th>
              </tr>
            </thead>
            <tbody>
              {immeuble.lots.map((lot) => (
                <tr key={lot.id}>
                  <td>
                    <strong>{lot.numero}</strong>
                  </td>
                  <td>{t(`lotType.${lot.type}`)}</td>
                  <td>{lot.etage === null ? '-' : `${lot.etage}`}</td>
                  <td>{lot.superficie === null ? '-' : `${lot.superficie} m²`}</td>
                  <td>{lot.tantiemes}</td>
                  <td>
                    {lot.coproprietaireNom ? (
                      <div>
                        <div>{lot.coproprietaireNom}</div>
                        <div className="muted small">
                          {[lot.coproprietaireEmail, lot.coproprietaireTelephone].filter(Boolean).join(' - ')}
                        </div>
                      </div>
                    ) : (
                      <span className="muted">{t('immeubles.noOwner')}</span>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      <section className="card">
        <h2>{t('immeubles.documents')}</h2>
        <ul className="doc-list">
          {documents.map((doc) => (
            <li key={doc.id}>
              <span className="badge badge-neutral">{t(`docType.${doc.type}`)}</span>
              <span className="doc-title">{doc.titre}</span>
              <span className="muted small">{formatDate(doc.dateDocument, lang)}</span>
            </li>
          ))}
        </ul>
      </section>
    </div>
  )
}
