import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { ApiError, api } from '../api/client'
import { Modal } from '../components/Modal'
import { useAuth } from '../auth/AuthContext'
import { formatDateTime } from '../format'
import { useI18n } from '../i18n/I18nContext'
import type { ImmeubleDetail, ImmeubleSummary, Prestataire, Ticket, TicketDetail } from '../types'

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

export function TicketsPage() {
  const { user } = useAuth()
  const { t, lang } = useI18n()
  const [tickets, setTickets] = useState<Ticket[] | null>(null)
  const [prestataires, setPrestataires] = useState<Prestataire[]>([])
  const [immeubles, setImmeubles] = useState<ImmeubleSummary[]>([])
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  const [detail, setDetail] = useState<TicketDetail | null>(null)
  const [detailBusy, setDetailBusy] = useState(false)

  const [createOpen, setCreateOpen] = useState(false)
  const [cImmeuble, setCImmeuble] = useState('')
  const [cLots, setCLots] = useState<ImmeubleDetail['lots']>([])
  const [cLot, setCLot] = useState('')
  const [cTitre, setCTitre] = useState('')
  const [cDescription, setCDescription] = useState('')
  const [cCategorie, setCCategorie] = useState('FUITE')
  const [cPriorite, setCPriorite] = useState('NORMALE')
  const [cError, setCError] = useState<string | null>(null)
  const [cBusy, setCBusy] = useState(false)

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
    } catch (err) {
      setNotice(err instanceof ApiError ? err.message : t('common.loadingError'))
    } finally {
      setDetailBusy(false)
    }
  }

  async function moveStatut(ticket: Ticket, nextStatut: string) {
    try {
      await api(`/api/tickets/${ticket.id}/statut`, { method: 'PATCH', body: { statut: nextStatut } })
      setNotice(t('tickets.statutOk'))
      load()
      if (detail?.ticket.id === ticket.id) {
        setDetail(await api<TicketDetail>(`/api/tickets/${ticket.id}`))
      }
    } catch (err) {
      setNotice(err instanceof ApiError ? err.message : t('common.loadingError'))
    }
  }

  async function assign(ticketId: string, assigneId: string) {
    try {
      await api(`/api/tickets/${ticketId}/assignation`, {
        method: 'PATCH',
        body: { assigneA: assigneId || null },
      })
      setNotice(t('tickets.assignationOk'))
      load()
      if (detail?.ticket.id === ticketId) {
        setDetail(await api<TicketDetail>(`/api/tickets/${ticketId}`))
      }
    } catch (err) {
      setNotice(err instanceof ApiError ? err.message : t('common.loadingError'))
    }
  }

  async function submitCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setCBusy(true)
    setCError(null)
    try {
      const target = cImmeuble || immeubles[0]?.id
      await api<TicketDetail>('/api/tickets', {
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
      setCreateOpen(false)
      setCTitre('')
      setCDescription('')
      setCLot('')
      setCLots([])
      setCImmeuble('')
      setNotice(t('tickets.createOk'))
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
              setCImmeuble('')
              setCLot('')
              setCError(null)
              setCreateOpen(true)
            }}
          >
            + {t('tickets.nouveau')}
          </button>
        ) : null}
      </div>

      {notice ? (
        <p className="success" role="status">
          {notice}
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

            <div>
              <h4>{t('tickets.pieces')}</h4>
              {detail.piecesJointes.length === 0 ? (
                <p className="muted small">{t('tickets.noPiece')}</p>
              ) : (
                <ul className="doc-list">
                  {detail.piecesJointes.map((piece) => (
                    <li key={piece.id}>
                      <span className="badge badge-neutral">Photo</span>
                      <span>{piece.nomFichier}</span>
                    </li>
                  ))}
                </ul>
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
                {t('tickets.create')}
              </button>
            </div>
          </form>
        </Modal>
      ) : null}
    </div>
  )
}
