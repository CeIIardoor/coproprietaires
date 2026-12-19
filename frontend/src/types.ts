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
  message: string
  stats: Record<string, number>
}

export const ROLE_LABELS: Record<Role, string> = {
  SYNDIC: 'Syndic',
  COPROPRIETAIRE: 'Coproprietaire',
  PRESTATAIRE: 'Prestataire',
}
