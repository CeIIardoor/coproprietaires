import { useCallback, useEffect, useRef, useState, type ChangeEvent, type FormEvent } from 'react'
import { ApiError, api, apiBlob, apiUpload } from '../api/client'
import { Modal } from '../components/Modal'
import { useAuth } from '../auth/AuthContext'
import { formatDateTime } from '../format'
import { compressImage } from '../image'
import { useI18n } from '../i18n/I18nContext'
import type { ImmeubleDetail, ImmeubleSummary, PieceJointe, Prestataire, Ticket, TicketDetail } from '../types'

const COLONNES = ['A_TRAITER', 'EN_COURS', 'ATTENTE_FOURNISSEUR', 'RESOLU']
const CATEGORIES = ['FUITE', 'ASCENSEUR', 'PROPRETE', 'ELECTRICITE', 'SERRURERIE', 'TRAVAUX', 'AUTRE']
const PRIORITES = ['BASSE', 'NORMALE', 'HAUTE', 'URGENTE']

function prioriteClass(priorite: string): string {
  switch (priorite) {
    case 'URGENTE':
      return 'badge badge-danger'
    case 'HAUTE':
      return 'badge badge-warn'
    case 'NORMALE':
      return 'badge badge-info'
    default:
      return 'badge badge-neutral'
  }
}

function AuthImage({
  path,
  alt,
  className,
  onClick,
}: {
  path: string
  alt: string
  className?: string
  onClick?: () => void
}) {
  const [url, setUrl] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    let objectUrl: string | null = null
    setUrl(null)
    apiBlob(path)
      .then((blob) => {
        if (!active) {
          return
        }
        objectUrl = URL.createObjectURL(blob)
        setUrl(objectUrl)
      })
      .catch(() => {
        if (active) {
          setUrl(null)
        }
      })
    return () => {
      active = false
      if (objectUrl) {
        URL.revokeObjectURL(objectUrl)
      }
    }
  }, [path])

  if (!url) {
    return <span className={`${className ?? ''} photo-placeholder`} aria-hidden="true" />
  }
  if (onClick) {
    return (
      <button type="button" className="photo-button" onClick={onClick}>
        <img src={url} alt={alt} className={className} />
      </button>
    )
  }
  return <img src={url} alt={alt} className={className} />
}

async function uploadPhoto(ticketId: string, file: File): Promise<PieceJointe> {
  const compressed = await compressImage(file)
  const form = new FormData()
  form.append('file', compressed)
  return apiUpload<PieceJointe>(`/api/tickets/${ticketId}/pieces`, form)
}

export function TicketsPage() {
  const { user } = useAuth()
  const { t, lang } = useI18n()
  const [tickets, setTickets] = useState<Ticket[] | null>(null)
  const [prestataires, setPrestataires] = useState<Prestataire[]>([])
  const [immeubles, setImmeubles] = useState<ImmeubleSummary[]>([])
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<{ type: 'ok' | 'err'; text: string } | null>(null)

  const [detail, setDetail] = useState<TicketDetail | null>(null)
  const [detailBusy, setDetailBusy] = useState(false)
  const [photoBusy, setPhotoBusy] = useState(false)
  const [photoError, setPhotoError] = useState<string | null>(null)
  const [photoView, setPhotoView] = useState<PieceJointe | null>(null)

  const [createOpen, setCreateOpen] = useState(false)
  const [cImmeuble, setCImmeuble] = useState('')
  const [cLots, setCLots] = useState<ImmeubleDetail['lots']>([])
  const [cLot, setCLot] = useState('')
  const [cTitre, setCTitre] = useState('')
  const [cDescription, setCDescription] = useState('')
  const [cCategorie, setCCategorie] = useState('FUITE')
  const [cPriorite, setCPriorite] = useState('NORMALE')
  const [cPhotos, setCPhotos] = useState<File[]>([])
  const [cError, setCError] = useState<string | null>(null)
  const [cBusy, setCBusy] = useState(false)
  const detailPhotoInput = useRef<HTMLInputElement | null>(null)

  const role = user?.role
  const canMove = role === 'SYNDIC' || role === 'PRESTATAIRE'
  const canCreate = role === 'SYNDIC' || role === 'COPROPRIETAIRE'

  const load = useCallback(() => {
    api<Ticket[]>('/api/tickets')
      .then((data) => {
        setTickets(data)
        setError(null)
      })
      .catch(() => setError(t('common.loadingError')))
  }, [t])

  useEffect(load, [load])

  useEffect(() => {
    if (role === 'SYNDIC') {
      api<Prestataire[]>('/api/tickets/prestataires').then(setPrestataires).catch(() => setPrestataires([]))
    }
    if (canCreate) {
      api<ImmeubleSummary[]>('/api/immeubles').then(setImmeubles).catch(() => setImmeubles([]))
    }
  }, [role, canCreate])

  useEffect(() => {
    if (!createOpen || !cImmeuble) {
      setCLots([])
      return
    }
    api<ImmeubleDetail>(`/api/immeubles/${cImmeuble}`)
      .then((data) => setCLots(data.lots))
      .catch(() => setCLots([]))
  }, [createOpen, cImmeuble])

  async function openDetail(id: string) {
    setDetailBusy(true)
    try {
      setDetail(await api<TicketDetail>(`/api/tickets/${id}`))
      setPhotoError(null)
    } catch (err) {
      setNotice({ type: 'err', text: err instanceof ApiError ? err.message : t('common.loadingError') })
    } finally {
      setDetailBusy(false)
    }
  }

  async function moveStatut(ticket: Ticket, nextStatut: string) {
    try {
      await api(`/api/tickets/${ticket.id}/statut`, { method: 'PATCH', body: { statut: nextStatut } })
      setNotice({ type: 'ok', text: t('tickets.statutOk') })
      load()
      if (detail?.ticket.id === ticket.id) {
        setDetail(await api<TicketDetail>(`/api/tickets/${ticket.id}`))
      }
    } catch (err) {
      setNotice({ type: 'err', text: err instanceof ApiError ? err.message : t('common.loadingError') })
    }
  }

  async function assign(ticketId: string, assigneId: string) {
    try {
      await api(`/api/tickets/${ticketId}/assignation`, {
        method: 'PATCH',
        body: { assigneA: assigneId || null },
      })
      setNotice({ type: 'ok', text: t('tickets.assignationOk') })
      load()
      if (detail?.ticket.id === ticketId) {
        setDetail(await api<TicketDetail>(`/api/tickets/${ticketId}`))
      }
    } catch (err) {
      setNotice({ type: 'err', text: err instanceof ApiError ? err.message : t('common.loadingError') })
    }
  }

  async function uploadDetailPhotos(event: ChangeEvent<HTMLInputElement>) {
    const files = Array.from(event.target.files ?? [])
    event.target.value = ''
    if (!detail || files.length === 0) {
      return
    }
    setPhotoBusy(true)
    setPhotoError(null)
    let uploaded = 0
    try {
      for (const file of files) {
        await uploadPhoto(detail.ticket.id, file)
        uploaded += 1
      }
      setDetail(await api<TicketDetail>(`/api/tickets/${detail.ticket.id}`))
      setNotice({ type: 'ok', text: t('tickets.photosAdded', { count: uploaded }) })
      load()
    } catch (err) {
      setPhotoError(err instanceof ApiError ? err.message : t('tickets.photoError'))
      if (uploaded > 0) {
        setDetail(await api<TicketDetail>(`/api/tickets/${detail.ticket.id}`))
        load()
      }
    } finally {
      setPhotoBusy(false)
    }
  }

  async function submitCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setCBusy(true)
    setCError(null)
    try {
      const target = cImmeuble || immeubles[0]?.id
      const created = await api<TicketDetail>('/api/tickets', {
        method: 'POST',
        body: {
          immeubleId: target,
          lotId: cLot || null,
          titre: cTitre,
          description: cDescription,
          categorie: cCategorie,
          priorite: cPriorite,
        },
      })
      let uploaded = 0
      let failed = 0
      for (const file of cPhotos) {
        try {
          await uploadPhoto(created.ticket.id, file)
          uploaded += 1
        } catch {
          failed += 1
        }
      }
      setCreateOpen(false)
      setCTitre('')
      setCDescription('')
      setCLot('')
      setCLots([])
      setCImmeuble('')
      setCPhotos([])
      if (failed > 0) {
        setNotice({
          type: 'err',
          text: t('tickets.createPhotosPartial', { ok: uploaded, failed }),
        })
      } else {
        setNotice({
          type: 'ok',
          text: uploaded > 0 ? t('tickets.createOkWithPhotos', { count: uploaded }) : t('tickets.createOk'),
        })
      }
      load()
    } catch (err) {
      setCError(err instanceof ApiError ? err.message : t('common.loadingError'))
    } finally {
      setCBusy(false)
    }
  }

  return (
    <div className="stack">
      <div className="page-head">
        <div>
          <h1 className="page-title">{t('tickets.title')}</h1>
          <p className="muted">{t('tickets.subtitle')}</p>
        </div>
        {canCreate ? (
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => {
              setCImmeuble(immeubles[0]?.id ?? '')
              setCLot('')
              setCError(null)
              setCPhotos([])
              setCreateOpen(true)
            }}
          >
            + {t('tickets.nouveau')}
          </button>
        ) : null}
      </div>

      {notice ? (
        <p className={notice.type === 'ok' ? 'success' : 'error'} role="status">
          {notice.text}
        </p>
      ) : null}
      {error ? <p className="error">{error}</p> : null}
      {!tickets && !error ? <p className="muted">{t('common.loading')}</p> : null}
      {detailBusy ? <p className="muted small">{t('common.loading')}</p> : null}

      {tickets ? (
        <div className="kanban">
          {COLONNES.map((colonne) => {
            const items = tickets.filter((ticket) => ticket.statut === colonne)
            const index = COLONNES.indexOf(colonne)
            return (
              <section className="kanban-col" key={colonne}>
                <header className="kanban-head">
                  <h2>{t(`tickets.col.${colonne}`)}</h2>
                  <span className="count">{items.length}</span>
                </header>
                <div className="kanban-list">
                  {items.length === 0 ? <p className="muted small kanban-empty">{t('tickets.empty')}</p> : null}
                  {items.map((ticket) => (
                    <article className="ticket-card" key={ticket.id}>
                      <button type="button" className="ticket-open" onClick={() => openDetail(ticket.id)}>
                        <span className={prioriteClass(ticket.priorite)}>{t(`priorite.${ticket.priorite}`)}</span>
                        <strong>{ticket.titre}</strong>
                        <span className="muted small">
                          {ticket.immeubleNom}
                          {ticket.lotNumero ? ` - ${ticket.lotNumero}` : ''}
                        </span>
                        <span className="muted small">
                          {t(`categorie.${ticket.categorie}`)} - {ticket.assigneNom ?? t('tickets.nonAssigne')}
                          {ticket.nbPiecesJointes > 0 ? ` - ${t('tickets.photosCount', { count: ticket.nbPiecesJointes })}` : ''}
                        </span>
                      </button>
                      {canMove ? (
                        <div className="ticket-move">
                          <button
                            type="button"
                            className="btn btn-small btn-ghost"
                            disabled={index === 0}
                            title={t('tickets.movePrev')}
                            aria-label={`${t('tickets.movePrev')} : ${ticket.titre}`}
                            onClick={() => moveStatut(ticket, COLONNES[index - 1])}
                          >
                            ‹
                          </button>
                          <button
                            type="button"
                            className="btn btn-small btn-ghost"
                            disabled={index === COLONNES.length - 1}
                            title={t('tickets.moveNext')}
                            aria-label={`${t('tickets.moveNext')} : ${ticket.titre}`}
                            onClick={() => moveStatut(ticket, COLONNES[index + 1])}
                          >
                            ›
                          </button>
                        </div>
                      ) : null}
                    </article>
                  ))}
                </div>
              </section>
            )
          })}
        </div>
      ) : null}

      {detail ? (
        <Modal title={t('tickets.detail')} onClose={() => setDetail(null)}>
          <div className="stack-sm">
            <div className="ticket-detail-head">
              <span className={prioriteClass(detail.ticket.priorite)}>{t(`priorite.${detail.ticket.priorite}`)}</span>
              <span className="badge badge-neutral">{t(`tickets.col.${detail.ticket.statut}`)}</span>
              <span className="badge badge-neutral">{t(`categorie.${detail.ticket.categorie}`)}</span>
            </div>
            <h3>{detail.ticket.titre}</h3>
            {detail.ticket.description ? <p>{detail.ticket.description}</p> : null}
            <dl className="kv">
              <dt>{t('tickets.immeuble')}</dt>
              <dd>
                {detail.ticket.immeubleNom}
                {detail.ticket.lotNumero ? ` - ${t('finances.lot')} ${detail.ticket.lotNumero}` : ''}
              </dd>
              <dt>{t('tickets.assigne')}</dt>
              <dd>{detail.ticket.assigneNom ?? t('tickets.nonAssigne')}</dd>
              <dt>{t('tickets.creePar')}</dt>
              <dd>{detail.ticket.creeParNom ?? '-'}</dd>
              <dt>{t('tickets.ouvertLe')}</dt>
              <dd>{formatDateTime(detail.ticket.dateCreation, lang)}</dd>
              {detail.ticket.dateCloture ? (
                <>
                  <dt>{t('tickets.clotureLe')}</dt>
                  <dd>{formatDateTime(detail.ticket.dateCloture, lang)}</dd>
                </>
              ) : null}
            </dl>

            {role === 'SYNDIC' ? (
              <label className="field">
                <span>{t('tickets.assigner')}</span>
                <select
                  value={detail.ticket.assigneId ?? ''}
                  onChange={(event) => assign(detail.ticket.id, event.target.value)}
                >
                  <option value="">{t('tickets.unassigned')}</option>
                  {prestataires.map((item) => (
                    <option key={item.id} value={item.id}>
                      {item.fullName}
                    </option>
                  ))}
                </select>
              </label>
            ) : null}

            {canMove ? (
              <div>
                <p className="field-label">{t('tickets.changeStatut')}</p>
                <div className="quick-actions">
                  {COLONNES.filter((colonne) => colonne !== detail.ticket.statut).map((colonne) => (
                    <button
                      key={colonne}
                      type="button"
                      className="btn btn-small btn-ghost"
                      onClick={() => moveStatut(detail.ticket, colonne)}
                    >
                      {t(`tickets.col.${colonne}`)}
                    </button>
                  ))}
                </div>
              </div>
            ) : null}

            <div className="stack-sm">
              <div className="photo-head">
                <h4>{t('tickets.pieces')}</h4>
                <button
                  type="button"
                  className="btn btn-small btn-ghost"
                  disabled={photoBusy}
                  onClick={() => detailPhotoInput.current?.click()}
                >
                  {photoBusy ? t('tickets.photoUploading') : `+ ${t('tickets.addPhotos')}`}
                </button>
                <input
                  ref={detailPhotoInput}
                  type="file"
                  accept="image/*"
                  multiple
                  className="visually-hidden"
                  onChange={uploadDetailPhotos}
                />
              </div>
              {photoError ? <p className="error">{photoError}</p> : null}
              {detail.piecesJointes.length === 0 ? (
                <p className="muted small">{t('tickets.noPiece')}</p>
              ) : (
                <div className="photo-grid">
                  {detail.piecesJointes.map((piece) => (
                    <figure className="photo-card" key={piece.id}>
                      {piece.thumbnailUrl ? (
                        <AuthImage
                          path={piece.thumbnailUrl}
                          alt={piece.nomFichier}
                          className="photo-thumb"
                          onClick={() => setPhotoView(piece)}
                        />
                      ) : (
                        <span className="badge badge-neutral">Photo</span>
                      )}
                      <figcaption className="muted small" title={piece.nomFichier}>
                        {piece.nomFichier}
                      </figcaption>
                    </figure>
                  ))}
                </div>
              )}
            </div>

            <div>
              <h4>{t('tickets.historique')}</h4>
              <ol className="timeline">
                {detail.historique.map((item) => (
                  <li key={item.id}>
                    <div>
                      {item.ancienStatut ? `${t(`tickets.col.${item.ancienStatut}`)} → ` : ''}
                      <strong>{t(`tickets.col.${item.nouveauStatut}`)}</strong>
                    </div>
                    <div className="muted small">
                      {formatDateTime(item.dateCreation, lang)}
                      {item.auteurNom ? ` - ${item.auteurNom}` : ''}
                      {item.commentaire ? ` - ${item.commentaire}` : ''}
                    </div>
                  </li>
                ))}
              </ol>
            </div>
          </div>
        </Modal>
      ) : null}

      {photoView ? (
        <Modal title={photoView.nomFichier} onClose={() => setPhotoView(null)}>
          <AuthImage path={photoView.url} alt={photoView.nomFichier} className="photo-full" />
          {photoView.tailleOctets ? (
            <p className="muted small">
              {photoView.largeur && photoView.hauteur ? `${photoView.largeur} x ${photoView.hauteur} px - ` : ''}
              {Math.max(1, Math.round(photoView.tailleOctets / 1024))} {t('unit.ko')}
            </p>
          ) : null}
        </Modal>
      ) : null}

      {createOpen ? (
        <Modal title={t('tickets.createTitle')} onClose={() => setCreateOpen(false)}>
          <form className="form" onSubmit={submitCreate}>
            <label className="field">
              <span>{t('tickets.immeuble')}</span>
              <select
                value={cImmeuble}
                onChange={(event) => {
                  setCImmeuble(event.target.value)
                  setCLot('')
                }}
                required
              >
                <option value="" disabled>
                  {t('tickets.immeuble')}
                </option>
                {immeubles.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.nom}
                  </option>
                ))}
              </select>
            </label>
            <label className="field">
              <span>{t('tickets.lot')}</span>
              <select value={cLot} onChange={(event) => setCLot(event.target.value)}>
                <option value="">{t('tickets.lotNone')}</option>
                {cLots.map((lot) => (
                  <option key={lot.id} value={lot.id}>
                    {lot.numero} - {t(`lotType.${lot.type}`)}
                  </option>
                ))}
              </select>
            </label>
            <label className="field">
              <span>{t('tickets.titre')}</span>
              <input
                value={cTitre}
                onChange={(event) => setCTitre(event.target.value)}
                placeholder={t('tickets.titrePlaceholder')}
                required
              />
            </label>
            <label className="field">
              <span>{t('tickets.description')}</span>
              <textarea
                rows={3}
                value={cDescription}
                onChange={(event) => setCDescription(event.target.value)}
                placeholder={t('tickets.descriptionPlaceholder')}
              />
            </label>
            <label className="field">
              <span>{t('tickets.photos')}</span>
              <input
                type="file"
                accept="image/*"
                multiple
                onChange={(event) => setCPhotos(Array.from(event.target.files ?? []))}
              />
              <span className="muted small">
                {cPhotos.length > 0
                  ? t('tickets.photosSelected', { count: cPhotos.length })
                  : t('tickets.photoHint')}
              </span>
            </label>
            <div className="field-row">
              <label className="field">
                <span>{t('tickets.categorie')}</span>
                <select value={cCategorie} onChange={(event) => setCCategorie(event.target.value)}>
                  {CATEGORIES.map((item) => (
                    <option key={item} value={item}>
                      {t(`categorie.${item}`)}
                    </option>
                  ))}
                </select>
              </label>
              <label className="field">
                <span>{t('tickets.priorite')}</span>
                <select value={cPriorite} onChange={(event) => setCPriorite(event.target.value)}>
                  {PRIORITES.map((item) => (
                    <option key={item} value={item}>
                      {t(`priorite.${item}`)}
                    </option>
                  ))}
                </select>
              </label>
            </div>
            {cError ? <p className="error">{cError}</p> : null}
            <div className="modal-actions">
              <button type="button" className="btn btn-ghost" onClick={() => setCreateOpen(false)}>
                {t('common.cancel')}
              </button>
              <button type="submit" className="btn btn-primary" disabled={cBusy}>
                {cBusy ? t('tickets.photoUploading') : t('tickets.create')}
              </button>
            </div>
          </form>
        </Modal>
      ) : null}
    </div>
  )
}
