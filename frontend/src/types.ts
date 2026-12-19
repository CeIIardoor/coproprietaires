export type Role = 'SYNDIC' | 'COPROPRIETAIRE' | 'PRESTATAIRE'

export interface User {
  id: string
  email: string
  fullName: string
  phone: string | null
  role: Role
}

export interface AdminUser extends User {
  enabled: boolean
  createdAt: string
}

export interface LoginResponse {
  token: string
  tokenType: string
  expiresInSeconds: number
  user: User
}

export interface DashboardResponse {
  role: Role
  name: string
  stats: Record<string, number>
}

export interface ImmeubleSummary {
  id: string
  nom: string
  adresse: string
  ville: string
  nbLots: number
  nbTantiemes: number
  lotsReels: number
  tantiemesReels: number
  nbCoproprietaires: number
  ticketsOuverts: number
  creances: number
}

export interface LotView {
  id: string
  numero: string
  type: string
  etage: number | null
  superficie: number | null
  tantiemes: number
  coproprietaireId: string | null
  coproprietaireNom: string | null
  coproprietaireEmail: string | null
  coproprietaireTelephone: string | null
}

export interface ImmeubleDetail {
  id: string
  nom: string
  adresse: string
  ville: string
  nbLots: number
  nbTantiemes: number
  tantiemesReels: number
  lots: LotView[]
}

export interface DocumentView {
  id: string
  immeubleId: string
  immeubleNom: string
  titre: string
  type: string
  fichierUrl: string | null
  tailleKo: number | null
  dateDocument: string
}

export interface PosteSummary {
  libelle: string
  prevu: number
  realise: number
}

export interface FinanceSummary {
  tresorerie: number
  soldeOuverture: number
  entrees: number
  sorties: number
  creances: number
  totalAppele: number
  totalEncaisse: number
  tauxRecouvrement: number
  postes: PosteSummary[]
}

export interface LigneAppel {
  id: string
  lotId: string
  lotNumero: string
  tantiemes: number
  coproprietaireNom: string
  coproprietaireEmail: string | null
  montant: number
  paye: number
  reste: number
  statut: string
  joursRetard: number
  niveauRelance: number
  nbPaiements: number
}

export interface AppelFonds {
  id: string
  immeubleId: string
  immeubleNom: string
  libelle: string
  type: string
  montantTotal: number
  dateEmission: string
  dateLimite: string
  statut: string
  encaisse: number
  reste: number
  lignes: LigneAppel[]
}

export interface Ticket {
  id: string
  titre: string
  description: string | null
  categorie: string
  priorite: string
  statut: string
  dateCreation: string
  dateCloture: string | null
  immeubleId: string
  immeubleNom: string
  lotNumero: string | null
  assigneId: string | null
  assigneNom: string | null
  creeParNom: string | null
  nbPiecesJointes: number
  nbEvenements: number
}

export interface HistoriqueItem {
  id: string
  ancienStatut: string | null
  nouveauStatut: string
  commentaire: string | null
  auteurNom: string | null
  dateCreation: string
}

export interface PieceJointe {
  id: string
  nomFichier: string
  url: string
}

export interface TicketDetail {
  ticket: Ticket
  historique: HistoriqueItem[]
  piecesJointes: PieceJointe[]
}

export interface Prestataire {
  id: string
  fullName: string
  email: string
}

export const ROLES: Role[] = ['SYNDIC', 'COPROPRIETAIRE', 'PRESTATAIRE']
