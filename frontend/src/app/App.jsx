import Layout from './Layout.jsx'
import LoginPage from '../modules/auth/pages/LoginPage.jsx'
import HabitacionesPage from '../modules/habitaciones/pages/HabitacionesPage.jsx'
import ReservasPage from '../modules/reservas/pages/ReservasPage.jsx'
import UsuariosPage from '../modules/usuarios/pages/UsuariosPage.jsx'
import SucursalesPage from '../modules/sucursales/pages/SucursalesPage.jsx'

function App() {
  return (
    <Layout>
      <LoginPage />
      <HabitacionesPage />
      <ReservasPage />
      <UsuariosPage />
      <SucursalesPage />
    </Layout>
  )
}

export default App
