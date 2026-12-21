export type Role = 'SYNDIC' | 'COPROPRIETAIRE' | 'PRESTATAIRE' | 'ADMIN'

export interface User {
  id: string
  email: string
  fullName: string
  phone: string | null
  role: Role
  immeubleId?: string | null
}

export interface PublicImmeuble {
  slug: string
  nom: string
  ville: string
}

export interface TenantInfo {
  apex: boolean
  admin: boolean
  id: string | null
  slug: string | null
  nom: string | null
  adresse: string | null
  ville: string | null
  demoAccounts: string[]
  demoPassword: string | null
}

export interface AdminBuilding {
  id: string
  nom: string
  adresse: string
  ville: string
  slug: string
  createdAt: string
  nbLots: number
  syndics: string | null
}

export interface CreatedBuilding {
  id: string
  nom: string
  slug: string
  syndicEmail: string
  certCommand: string
  certOk: boolean
  certMessage: string | null
}

export interface DemandeAbonnement {
  id: string
  agence: string
  contactNom: string
  email: string
  telephone: string | null
  message: string | null
  statut: 'NOUVELLE' | 'TRAITEE'
  createdAt: string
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
  coproprietaireTelephone: string | null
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
  thumbnailUrl: string | null
  contentType: string | null
  tailleOctets: number | null
  largeur: number | null
  hauteur: number | null
}

export interface RelanceResult {
  niveau: number
  canal: string
  statut: 'ENVOYE' | 'ECHEC' | 'NON_CONFIGURE' | 'DESTINATAIRE_ABSENT'
  destinataire: string | null
  fournisseur: string | null
  fournisseurMessageId: string | null
  erreur: string | null
}

export interface JournalEnvoi {
  id: string
  relanceId: string
  niveau: number
  canal: string
  fournisseur: string | null
  destinataire: string | null
  sujet: string | null
  contenu: string | null
  statut: string
  fournisseurMessageId: string | null
  erreur: string | null
  dateEnvoi: string
  coproprietaireNom: string | null
  lotNumero: string | null
  immeubleNom: string
  appelLibelle: string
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
