import { useState } from 'react'
import Layout from './Layout.jsx'
import DashboardPage from '../modules/dashboard/pages/DashboardPage.jsx'
import LoginPage from '../modules/auth/pages/LoginPage.jsx'
import HabitacionesPage from '../modules/habitaciones/pages/HabitacionesPage.jsx'
import ReservasPage from '../modules/reservas/pages/ReservasPage.jsx'
import UsuariosPage from '../modules/usuarios/pages/UsuariosPage.jsx'
import SucursalesPage from '../modules/sucursales/pages/SucursalesPage.jsx'
import { getSession, login, logout } from '../modules/auth/services/authService.js'

function App() {
  const [session, setSession] = useState(getSession)
  const [activeView, setActiveView] = useState('resumen')

  if (!session) {
    return <LoginPage onLogin={loginAndStoreSession} />
  }

  function loginAndStoreSession(credentials) {
    return login(credentials).then((newSession) => {
      setSession(newSession)
      setActiveView('resumen')
    })
  }

  function closeSession() {
    logout()
    setSession(null)
  }

  const pages = {
    resumen: <DashboardPage session={session} onNavigate={setActiveView} />,
    habitaciones: <HabitacionesPage />,
    reservas: <ReservasPage />,
    usuarios: <UsuariosPage />,
    sucursales: <SucursalesPage />,
  }

  return (
    <Layout session={session} activeView={activeView} onNavigate={setActiveView} onLogout={closeSession}>
      {pages[activeView]}
    </Layout>
  )
}

export default App
