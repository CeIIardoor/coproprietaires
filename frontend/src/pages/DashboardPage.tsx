import { useEffect, useState } from 'react'
import { ApiError, api } from '../api/client'
import type { DashboardResponse } from '../types'

const STAT_LABELS: Record<string, string> = {
  comptes: 'Comptes actifs',
  syndics: 'Syndics',
  coproprietaires: 'Coproprietaires',
  prestataires: 'Prestataires',
}

const NEXT_MODULES: Record<string, string[]> = {
  SYNDIC: [
    'Lot 1 - Immeubles, lots et coproprietaires',
    'Lot 2 - Appels de fonds et suivi des paiements',
    'Lot 3 - Budget previsionnel et tresorerie',
    'Lot 4 - Tickets Kanban et prestataires',
  ],
  COPROPRIETAIRE: [
    'Consulter mes charges et mes appels de fonds',
    'Signaler un incident (fuite, ascenseur, proprete)',
    'Consulter les documents de la copropriete',
  ],
  PRESTATAIRE: [
    'Voir les tickets assignes',
    'Mettre a jour le statut et ajouter des photos',
  ],
}

export function DashboardPage() {
  const [data, setData] = useState<DashboardResponse | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api<DashboardResponse>('/api/dashboard')
      .then(setData)
      .catch((err: unknown) => {
        setError(err instanceof ApiError ? err.message : 'Impossible de charger le tableau de bord')
      })
  }, [])

  if (error) {
    return <p className="error">{error}</p>
  }
  if (!data) {
    return <p className="muted">Chargement du tableau de bord...</p>
  }

  return (
    <div className="stack">
      <div>
        <h1 className="page-title">Bonjour, {data.name}</h1>
        <p className="muted">{data.message}</p>
      </div>

      <section className="cards">
        {Object.entries(data.stats).map(([key, value]) => (
          <div className="card stat" key={key}>
            <span className="stat-value">{value}</span>
            <span className="stat-label">{STAT_LABELS[key] ?? key}</span>
          </div>
        ))}
      </section>

      <section className="card">
        <h2>Prochaines etapes</h2>
        <ul className="todo">
          {(NEXT_MODULES[data.role] ?? []).map((item) => (
            <li key={item}>{item}</li>
          ))}
        </ul>
      </section>
    </div>
  )
}
