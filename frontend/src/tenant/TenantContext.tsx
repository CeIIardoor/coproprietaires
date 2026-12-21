import { createContext, useContext, useEffect, type ReactNode } from 'react'
import type { TenantInfo } from '../types'

const TenantContext = createContext<TenantInfo | null>(null)

export function TenantProvider({ tenant, children }: { tenant: TenantInfo; children: ReactNode }) {
  useEffect(() => {
    if (tenant.nom) {
      document.title = tenant.nom
    }
  }, [tenant.nom])

  return <TenantContext.Provider value={tenant}>{children}</TenantContext.Provider>
}

export function useTenant(): TenantInfo {
  const tenant = useContext(TenantContext)
  if (!tenant) {
    throw new Error('useTenant doit etre utilise dans TenantProvider')
  }
  return tenant
}
