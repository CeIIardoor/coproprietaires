import { useEffect, useState } from 'react'
import { api, buildQuery } from '../api/client'
import { formatDate } from '../format'
import { useI18n } from '../i18n/I18nContext'
import type { DocumentView, ImmeubleSummary } from '../types'

const DOC_TYPES = ['PV_AG', 'REGLEMENT', 'CONTRAT', 'DEVIS', 'AUTRE']

export function DocumentsPage() {
  const { t, lang } = useI18n()
  const [docs, setDocs] = useState<DocumentView[] | null>(null)
  const [immeubles, setImmeubles] = useState<ImmeubleSummary[]>([])
  const [immeubleId, setImmeubleId] = useState('')
  const [type, setType] = useState('')
  const [notice, setNotice] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api<ImmeubleSummary[]>('/api/immeubles').then(setImmeubles).catch(() => setImmeubles([]))
  }, [])

  useEffect(() => {
    api<DocumentView[]>(`/api/documents${buildQuery({ immeubleId })}`)
      .then((data) => {
        setDocs(data)
        setError(null)
      })
      .catch(() => setError(t('common.loadingError')))
  }, [immeubleId, t])

  const visible = (docs ?? []).filter((doc) => !type || doc.type === type)

  return (
    <div className="stack">
      <div>
        <h1 className="page-title">{t('documents.title')}</h1>
        <p className="muted">{t('documents.subtitle')}</p>
      </div>

      <div className="filters">
        <select value={immeubleId} onChange={(event) => setImmeubleId(event.target.value)} aria-label={t('documents.immeuble')}>
          <option value="">{t('finances.allImmeubles')}</option>
          {immeubles.map((item) => (
            <option key={item.id} value={item.id}>
              {item.nom}
            </option>
          ))}
        </select>
        <select value={type} onChange={(event) => setType(event.target.value)} aria-label={t('finances.type')}>
          <option value="">{t('common.all')}</option>
          {DOC_TYPES.map((item) => (
            <option key={item} value={item}>
              {t(`docType.${item}`)}
            </option>
          ))}
        </select>
      </div>

      {notice ? (
        <p className="success" role="status">
          {notice}
        </p>
      ) : null}
      {error ? <p className="error">{error}</p> : null}
      {!docs && !error ? <p className="muted">{t('common.loading')}</p> : null}

      {docs ? (
        <section className="card">
          {visible.length === 0 ? (
            <p className="muted">{t('documents.none')}</p>
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>{t('documents.titre')}</th>
                    <th>{t('finances.type')}</th>
                    <th>{t('documents.immeuble')}</th>
                    <th>{t('documents.date')}</th>
                    <th>{t('documents.taille')}</th>
                    <th />
                  </tr>
                </thead>
                <tbody>
                  {visible.map((doc) => (
                    <tr key={doc.id}>
                      <td>
                        <strong>{doc.titre}</strong>
                      </td>
                      <td>
                        <span className="badge badge-neutral">{t(`docType.${doc.type}`)}</span>
                      </td>
                      <td>{doc.immeubleNom}</td>
                      <td>{formatDate(doc.dateDocument, lang)}</td>
                      <td>{doc.tailleKo === null ? '-' : `${doc.tailleKo} ${t('unit.ko')}`}</td>
                      <td>
                        <button
                          type="button"
                          className="btn btn-small btn-ghost"
                          onClick={() => setNotice(t('documents.simulated', { titre: doc.titre }))}
                        >
                          {t('documents.telecharger')}
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      ) : null}
    </div>
  )
}
