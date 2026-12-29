function Layout({ children, session, activeView, onNavigate, onLogout }) {
  const isAdmin = session.roles.includes('ADMINISTRADOR')

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <span className="brand-mark">H</span>
          <div>
            <strong>Hotel</strong>
            <span>distribuido</span>
          </div>
        </div>
        <div className="sidebar-label">OPERACION</div>
        <nav className="sidebar-nav" aria-label="Navegacion principal">
          <NavButton active={activeView === 'resumen'} onClick={() => onNavigate('resumen')} icon="grid" label="Resumen" />
          <NavButton active={activeView === 'reservas'} onClick={() => onNavigate('reservas')} icon="calendar" label="Reservas" />
          <NavButton active={activeView === 'habitaciones'} onClick={() => onNavigate('habitaciones')} icon="bed" label="Habitaciones" />
          <NavButton active={activeView === 'sucursales'} onClick={() => onNavigate('sucursales')} icon="pin" label="Sucursales" />
          {isAdmin && <NavButton active={activeView === 'usuarios'} onClick={() => onNavigate('usuarios')} icon="users" label="Usuarios" />}
        </nav>
        <div className="sidebar-footer">
          <div className="system-status"><span /> Sistema operativo</div>
          <button className="logout-button" onClick={onLogout}>Cerrar sesion</button>
        </div>
      </aside>
      <div className="main-shell">
        <header className="topbar">
          <div className="mobile-brand"><span className="brand-mark">H</span> Hotel distribuido</div>
          <div className="topbar-user">
            <div className="avatar">{(session.name || 'U').slice(0, 1).toUpperCase()}</div>
            <div className="user-copy"><strong>{session.name || 'Usuario'}</strong><span>{session.roles[0]}</span></div>
          </div>
        </header>
        <main className="content-area">{children}</main>
      </div>
    </div>
  )
}

function NavButton({ active, onClick, icon, label }) {
  return <button className={`nav-button ${active ? 'active' : ''}`} onClick={onClick}><span className={`nav-icon icon-${icon}`} />{label}</button>
}

export default Layout
