import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { ApiError, api, buildQuery } from '../api/client'
import { Modal } from '../components/Modal'
import { formatDate, formatDateTime, formatMoney } from '../format'
import { useI18n } from '../i18n/I18nContext'
import type { AppelFonds, FinanceSummary, ImmeubleSummary, JournalEnvoi, LigneAppel, RelanceResult } from '../types'

interface Notice {
  type: 'ok' | 'err'
  text: string
}

const APPEL_TYPES = ['CHARGES_COURANTES', 'TRAVAUX', 'FONDS_RESERVE']
const MODES = ['VIREMENT', 'ESPECES', 'CHEQUE', 'CARTE']
const CANAUX = ['EMAIL', 'SMS']

function statutClass(statut: string): string {
  switch (statut) {
    case 'PAYE':
      return 'badge badge-success'
    case 'PARTIEL':
    case 'A_VENIR':
      return 'badge badge-info'
    case 'EN_RETARD':
      return 'badge badge-warn'
    default:
      return 'badge badge-danger'
  }
}

function envoiStatutClass(statut: string): string {
  switch (statut) {
    case 'ENVOYE':
      return 'badge badge-success'
    case 'NON_CONFIGURE':
      return 'badge badge-warn'
    default:
      return 'badge badge-danger'
  }
}

function isoInDays(days: number): string {
  const date = new Date()
  date.setDate(date.getDate() + days)
  return date.toISOString().slice(0, 10)
}

export function FinancesPage() {
  const { t, lang } = useI18n()
  const [searchParams] = useSearchParams()
  const [immeubleId, setImmeubleId] = useState(searchParams.get('immeubleId') ?? '')
  const [immeubles, setImmeubles] = useState<ImmeubleSummary[]>([])
  const [summary, setSummary] = useState<FinanceSummary | null>(null)
  const [appels, setAppels] = useState<AppelFonds[]>([])
  const [journal, setJournal] = useState<JournalEnvoi[]>([])
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<Notice | null>(null)

  const [payTarget, setPayTarget] = useState<{ appelId: string; ligne: LigneAppel } | null>(null)
  const [payMontant, setPayMontant] = useState('')
  const [payMode, setPayMode] = useState('VIREMENT')
  const [payRef, setPayRef] = useState('')
  const [payError, setPayError] = useState<string | null>(null)
  const [payBusy, setPayBusy] = useState(false)

  const [relanceTarget, setRelanceTarget] = useState<{ appelId: string; ligne: LigneAppel } | null>(null)
  const [canal, setCanal] = useState('EMAIL')
  const [relanceBusy, setRelanceBusy] = useState(false)

  const [newOpen, setNewOpen] = useState(false)
  const [newImmeuble, setNewImmeuble] = useState('')
  const [newLibelle, setNewLibelle] = useState('')
  const [newType, setNewType] = useState('CHARGES_COURANTES')
  const [newMontant, setNewMontant] = useState('')
  const [newLimite, setNewLimite] = useState(isoInDays(30))
  const [newError, setNewError] = useState<string | null>(null)
  const [newBusy, setNewBusy] = useState(false)

  const load = useCallback(() => {
    const query = buildQuery({ immeubleId })
    Promise.all([
      api<FinanceSummary>(`/api/finances/summary${query}`),
      api<AppelFonds[]>(`/api/finances/appels-fonds${query}`),
      api<JournalEnvoi[]>(`/api/finances/journal-envois${query}`),
    ])
      .then(([s, a, j]) => {
        setSummary(s)
        setAppels(a)
        setJournal(j)
        setError(null)
      })
      .catch(() => setError(t('common.loadingError')))
  }, [immeubleId, t])

  useEffect(() => {
    api<ImmeubleSummary[]>('/api/immeubles').then(setImmeubles).catch(() => setImmeubles([]))
  }, [])

  useEffect(() => {
    load()
  }, [load])

  function openPay(appelId: string, ligne: LigneAppel) {
    setPayTarget({ appelId, ligne })
    setPayMontant(String(ligne.reste))
    setPayMode('VIREMENT')
    setPayRef('')
    setPayError(null)
  }

  async function submitPay(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!payTarget) {
      return
    }
    setPayBusy(true)
    setPayError(null)
    try {
      const montant = Number(payMontant)
      await api(`/api/finances/appels-fonds/${payTarget.appelId}/lignes/${payTarget.ligne.id}/paiements`, {
        method: 'POST',
        body: { montant, mode: payMode, reference: payRef || null },
      })
      setNotice({ type: 'ok', text: t('finances.paiementOk', { montant: formatMoney(montant, lang) }) })
      setPayTarget(null)
      load()
    } catch (err) {
      setPayError(err instanceof ApiError ? err.message : t('common.loadingError'))
    } finally {
      setPayBusy(false)
    }
  }

  async function submitRelance(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!relanceTarget) {
      return
    }
    setRelanceBusy(true)
    try {
      const res = await api<RelanceResult>(
        `/api/finances/appels-fonds/${relanceTarget.appelId}/lignes/${relanceTarget.ligne.id}/relances`,
        { method: 'POST', body: { canal } },
      )
      if (res.statut === 'ENVOYE') {
        setNotice({
          type: 'ok',
          text: t('finances.relanceOk', {
            niveau: res.niveau,
            canal: t(`finances.canal.${res.canal}`),
            destinataire: res.destinataire ?? '-',
          }),
        })
      } else {
        setNotice({
          type: 'err',
          text: t('finances.relanceNotSent', {
            niveau: res.niveau,
            canal: t(`finances.canal.${res.canal}`),
            raison: t(`finances.envoiStatut.${res.statut}`),
            detail: res.erreur ? ` (${res.erreur})` : '',
          }),
        })
      }
      setRelanceTarget(null)
      load()
    } catch (err) {
      setNotice({ type: 'err', text: err instanceof ApiError ? err.message : t('common.loadingError') })
      setRelanceTarget(null)
    } finally {
      setRelanceBusy(false)
    }
  }

  async function submitNewAppel(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setNewBusy(true)
    setNewError(null)
    try {
      const target = newImmeuble || immeubleId || immeubles[0]?.id
      if (!target) {
        setNewError(t('common.loadingError'))
        return
      }
      await api('/api/finances/appels-fonds', {
        method: 'POST',
        body: {
          immeubleId: target,
          libelle: newLibelle,
          type: newType,
          montantTotal: Number(newMontant),
          dateLimite: newLimite,
        },
      })
      setNewOpen(false)
      setNewLibelle('')
      setNewMontant('')
      setNotice({ type: 'ok', text: t('newAppel.ok', { count: '-' }) })
      load()
    } catch (err) {
      setNewError(err instanceof ApiError ? err.message : t('common.loadingError'))
    } finally {
      setNewBusy(false)
    }
  }

  const maxPoste = Math.max(1, ...(summary?.postes.map((p) => Math.max(p.prevu, p.realise)) ?? [1]))

  return (
    <div className="stack">
      <div className="page-head">
        <div>
          <h1 className="page-title">{t('finances.title')}</h1>
          <p className="muted">{t('finances.subtitle')}</p>
        </div>
        <div className="page-head-actions">
          <select value={immeubleId} onChange={(event) => setImmeubleId(event.target.value)} aria-label={t('newAppel.immeuble')}>
            <option value="">{t('finances.allImmeubles')}</option>
            {immeubles.map((item) => (
              <option key={item.id} value={item.id}>
                {item.nom}
              </option>
            ))}
          </select>
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => {
              setNewImmeuble(immeubleId || immeubles[0]?.id || '')
              setNewError(null)
              setNewOpen(true)
            }}
          >
            + {t('finances.nouvelAppel')}
          </button>
        </div>
      </div>

      {notice ? (
        <p className={notice.type === 'ok' ? 'success' : 'error'} role="status">
          {notice.text}
        </p>
      ) : null}
      {error ? <p className="error">{error}</p> : null}
      {!summary && !error ? <p className="muted">{t('common.loading')}</p> : null}

      {summary ? (
        <>
          <section className="cards">
            <div className="card stat">
              <span className={`stat-value${summary.tresorerie < 0 ? ' negative' : ''}`}>
                {formatMoney(summary.tresorerie, lang)}
              </span>
              <span className="stat-label">{t('finances.tresorerie')}</span>
            </div>
            <div className="card stat">
              <span className="stat-value">{formatMoney(summary.entrees, lang)}</span>
              <span className="stat-label">{t('finances.entrees')}</span>
            </div>
            <div className="card stat">
              <span className="stat-value">{formatMoney(summary.sorties, lang)}</span>
              <span className="stat-label">{t('finances.sorties')}</span>
            </div>
            <div className="card stat">
              <span className="stat-value negative">{formatMoney(summary.creances, lang)}</span>
              <span className="stat-label">{t('finances.creances')}</span>
            </div>
            <div className="card stat">
              <span className="stat-value">{summary.tauxRecouvrement} %</span>
              <span className="stat-label">{t('finances.taux')}</span>
            </div>
          </section>

          <section className="card">
            <h2>{t('finances.budgetTitle')}</h2>
            <div className="bars">
              {summary.postes.map((poste) => (
                <div className="bar-row" key={poste.libelle}>
                  <div className="bar-label">{poste.libelle}</div>
                  <div className="bar-track">
                    <div className="bar bar-budget" style={{ width: `${(poste.prevu / maxPoste) * 100}%` }} />
                    <div
                      className={`bar bar-real${poste.realise > poste.prevu ? ' over' : ''}`}
                      style={{ width: `${(poste.realise / maxPoste) * 100}%` }}
                    />
                  </div>
                  <div className="bar-values">
                    <span>
                      {t('finances.prevu')} : {formatMoney(poste.prevu, lang)}
                    </span>
                    <span>
                      {t('finances.realise')} : {formatMoney(poste.realise, lang)}
                    </span>
                  </div>
                </div>
              ))}
            </div>
            <div className="legend">
              <span className="legend-item">
                <i className="dot dot-budget" /> {t('finances.prevu')}
              </span>
              <span className="legend-item">
                <i className="dot dot-real" /> {t('finances.realise')}
              </span>
            </div>
          </section>
        </>
      ) : null}

      <section className="stack">
        <h2 className="section-title">{t('finances.appelsTitle')}</h2>
        {appels.length === 0 && summary ? <p className="muted">{t('finances.noAppel')}</p> : null}
        {appels.map((appel) => (
          <article className="card appel-card" key={appel.id}>
            <div className="appel-head">
              <div>
                <h3>{appel.libelle}</h3>
                <p className="muted">
                  {appel.immeubleNom} - {t(`finances.type.${appel.type}`)} - {t('finances.dateEmission')}{' '}
                  {formatDate(appel.dateEmission, lang)} - {t('finances.dateLimite')} {formatDate(appel.dateLimite, lang)}
                </p>
              </div>
              <div className="appel-totals">
                <span>{formatMoney(appel.montantTotal, lang)}</span>
                <span className="muted small">
                  {t('finances.encaisse')} : {formatMoney(appel.encaisse, lang)} - {t('finances.reste')} :{' '}
                  {formatMoney(appel.reste, lang)}
                </span>
              </div>
            </div>
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>{t('finances.lot')}</th>
                    <th>{t('finances.coproprietaire')}</th>
                    <th>{t('finances.montant')}</th>
                    <th>{t('finances.paye')}</th>
                    <th>{t('finances.reste')}</th>
                    <th>{t('finances.statut')}</th>
                    <th>{t('finances.actions')}</th>
                  </tr>
                </thead>
                <tbody>
                  {appel.lignes.map((ligne) => (
                    <tr key={ligne.id}>
                      <td>
                        <strong>{ligne.lotNumero}</strong>
                      </td>
                      <td>{ligne.coproprietaireNom}</td>
                      <td>{formatMoney(ligne.montant, lang)}</td>
                      <td>{formatMoney(ligne.paye, lang)}</td>
                      <td>{formatMoney(ligne.reste, lang)}</td>
                      <td>
                        <span className={statutClass(ligne.statut)}>{t(`statut.${ligne.statut}`)}</span>
                        {ligne.joursRetard > 0 ? (
                          <div className="muted small">{t('retard.jours', { jours: ligne.joursRetard })}</div>
                        ) : null}
                        {ligne.niveauRelance > 0 ? (
                          <div className="muted small">{t('finances.relanceLevel', { level: ligne.niveauRelance })}</div>
                        ) : null}
                      </td>
                      <td>
                        <div className="row-actions">
                          {ligne.reste > 0 ? (
                            <button type="button" className="btn btn-small btn-primary" onClick={() => openPay(appel.id, ligne)}>
                              {t('finances.encaisser')}
                            </button>
                          ) : null}
                          {ligne.reste > 0 && ligne.niveauRelance < 3 ? (
                            <button
                              type="button"
                              className="btn btn-small btn-ghost"
                              onClick={() => {
                                setCanal('EMAIL')
                                setRelanceTarget({ appelId: appel.id, ligne })
                              }}
                            >
                              {t('finances.relancer')}
                            </button>
                          ) : null}
                          {ligne.reste > 0 && ligne.niveauRelance >= 3 ? (
                            <span className="muted small">{t('finances.relancesMax')}</span>
                          ) : null}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </article>
        ))}
      </section>

      <section className="card">
        <h2>{t('finances.journalTitle')}</h2>
        <p className="muted small">{t('finances.journalSubtitle')}</p>
        {journal.length === 0 ? (
          <p className="muted small">{t('finances.journalEmpty')}</p>
        ) : (
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>{t('finances.dateEnvoi')}</th>
                  <th>{t('finances.niveau')}</th>
                  <th>{t('finances.destinataire')}</th>
                  <th>{t('finances.canal')}</th>
                  <th>{t('finances.statutEnvoi')}</th>
                  <th>{t('finances.detail')}</th>
                </tr>
              </thead>
              <tbody>
                {journal.map((envoi) => (
                  <tr key={envoi.id}>
                    <td>{formatDateTime(envoi.dateEnvoi, lang)}</td>
                    <td>
                      {envoi.niveau}
                      <div className="muted small">
                        {envoi.coproprietaireNom ?? '-'}
                        {envoi.lotNumero ? ` - ${envoi.lotNumero}` : ''}
                      </div>
                    </td>
                    <td>{envoi.destinataire ?? '-'}</td>
                    <td>{t(`finances.canal.${envoi.canal}`)}</td>
                    <td>
                      <span className={envoiStatutClass(envoi.statut)}>{t(`finances.envoiStatut.${envoi.statut}`)}</span>
                      {envoi.erreur ? <div className="muted small">{envoi.erreur}</div> : null}
                    </td>
                    <td className="journal-detail">
                      {envoi.sujet}
                      <div className="muted small">{envoi.fournisseur ?? ''}{envoi.fournisseurMessageId ? ` - ${envoi.fournisseurMessageId}` : ''}</div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {payTarget ? (
        <Modal
          title={t('finances.paiementTitle')}
          onClose={() => setPayTarget(null)}
        >
          <p className="muted">
            {t('finances.paiementFor', { nom: payTarget.ligne.coproprietaireNom, lot: payTarget.ligne.lotNumero })} -{' '}
            {t('finances.reste')} : {formatMoney(payTarget.ligne.reste, lang)}
          </p>
          <form className="form" onSubmit={submitPay}>
            <label className="field">
              <span>{t('finances.montantRecu')}</span>
              <input
                type="number"
                min="0.01"
                step="0.01"
                max={payTarget.ligne.reste}
                value={payMontant}
                onChange={(event) => setPayMontant(event.target.value)}
                required
              />
            </label>
            <label className="field">
              <span>{t('finances.mode')}</span>
              <select value={payMode} onChange={(event) => setPayMode(event.target.value)}>
                {MODES.map((mode) => (
                  <option key={mode} value={mode}>
                    {t(`finances.mode.${mode}`)}
                  </option>
                ))}
              </select>
            </label>
            <label className="field">
              <span>{t('finances.reference')}</span>
              <input
                value={payRef}
                onChange={(event) => setPayRef(event.target.value)}
                placeholder={t('finances.referencePlaceholder')}
              />
            </label>
            {payError ? <p className="error">{payError}</p> : null}
            <div className="modal-actions">
              <button type="button" className="btn btn-ghost" onClick={() => setPayTarget(null)}>
                {t('common.cancel')}
              </button>
              <button type="submit" className="btn btn-primary" disabled={payBusy}>
                {t('finances.validerPaiement')}
              </button>
            </div>
          </form>
        </Modal>
      ) : null}

      {relanceTarget ? (
        <Modal
          title={t('finances.relanceTitle', { nom: relanceTarget.ligne.coproprietaireNom })}
          onClose={() => setRelanceTarget(null)}
        >
          <p className="muted">{t('finances.relanceText')}</p>
          <dl className="kv">
            <dt>{t('finances.email')}</dt>
            <dd>{relanceTarget.ligne.coproprietaireEmail ?? t('finances.noContact')}</dd>
            <dt>{t('finances.telephone')}</dt>
            <dd>{relanceTarget.ligne.coproprietaireTelephone ?? t('finances.noContact')}</dd>
          </dl>
          <form className="form" onSubmit={submitRelance}>
            <label className="field">
              <span>{t('finances.canal')}</span>
              <select value={canal} onChange={(event) => setCanal(event.target.value)}>
                {CANAUX.map((item) => (
                  <option key={item} value={item}>
                    {t(`finances.canal.${item}`)}
                  </option>
                ))}
              </select>
            </label>
            <div className="modal-actions">
              <button type="button" className="btn btn-ghost" onClick={() => setRelanceTarget(null)}>
                {t('common.cancel')}
              </button>
              <button type="submit" className="btn btn-primary" disabled={relanceBusy}>
                {t('finances.envoyerRelance')}
              </button>
            </div>
          </form>
        </Modal>
      ) : null}

      {newOpen ? (
        <Modal title={t('newAppel.title')} onClose={() => setNewOpen(false)}>
          <form className="form" onSubmit={submitNewAppel}>
            <label className="field">
              <span>{t('newAppel.immeuble')}</span>
              <select value={newImmeuble} onChange={(event) => setNewImmeuble(event.target.value)} required>
                {immeubles.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.nom}
                  </option>
                ))}
              </select>
            </label>
            <label className="field">
              <span>{t('finances.libelle')}</span>
              <input value={newLibelle} onChange={(event) => setNewLibelle(event.target.value)} required />
            </label>
            <label className="field">
              <span>{t('finances.type')}</span>
              <select value={newType} onChange={(event) => setNewType(event.target.value)}>
                {APPEL_TYPES.map((item) => (
                  <option key={item} value={item}>
                    {t(`finances.type.${item}`)}
                  </option>
                ))}
              </select>
            </label>
            <label className="field">
              <span>{t('finances.montantTotal')} (MAD)</span>
              <input
                type="number"
                min="0.01"
                step="0.01"
                value={newMontant}
                onChange={(event) => setNewMontant(event.target.value)}
                required
              />
            </label>
            <label className="field">
              <span>{t('finances.dateLimite')}</span>
              <input type="date" value={newLimite} onChange={(event) => setNewLimite(event.target.value)} required />
            </label>
            <p className="muted small">{t('newAppel.repartition')}</p>
            {newError ? <p className="error">{newError}</p> : null}
            <div className="modal-actions">
              <button type="button" className="btn btn-ghost" onClick={() => setNewOpen(false)}>
                {t('common.cancel')}
              </button>
              <button type="submit" className="btn btn-primary" disabled={newBusy}>
                {t('newAppel.submit')}
              </button>
            </div>
          </form>
        </Modal>
      ) : null}
    </div>
  )
}
