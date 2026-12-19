import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './auth/AuthContext'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { Layout } from './components/Layout'
import { DashboardPage } from './pages/DashboardPage'
import { DocumentsPage } from './pages/DocumentsPage'
import { FinancesPage } from './pages/FinancesPage'
import { ImmeubleDetailPage } from './pages/ImmeubleDetailPage'
import { ImmeublesPage } from './pages/ImmeublesPage'
import { LoginPage } from './pages/LoginPage'
import { TicketsPage } from './pages/TicketsPage'
import { UsersPage } from './pages/UsersPage'

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route element={<ProtectedRoute />}>
            <Route element={<Layout />}>
              <Route path="/" element={<DashboardPage />} />
              <Route path="/immeubles" element={<ImmeublesPage />} />
              <Route path="/immeubles/:id" element={<ImmeubleDetailPage />} />
              <Route path="/tickets" element={<TicketsPage />} />
              <Route path="/documents" element={<DocumentsPage />} />
              <Route element={<ProtectedRoute roles={['SYNDIC']} />}>
                <Route path="/finances" element={<FinancesPage />} />
                <Route path="/utilisateurs" element={<UsersPage />} />
              </Route>
            </Route>
          </Route>
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </AuthProvider>
    </BrowserRouter>
  )
}
