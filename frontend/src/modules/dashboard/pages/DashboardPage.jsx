function DashboardPage({ session, onNavigate }) {
  const isAdmin = session.roles.includes('ADMINISTRADOR')
  return (
    <div className="dashboard-page">
      <div className="page-heading"><div><span className="eyebrow eyebrow-dark">PANEL DE CONTROL</span><h1>Buenos dias, {session.name || 'equipo'}.</h1><p>Esto es lo que esta pasando en tu operacion hoy.</p></div><button className="primary-button compact" onClick={() => onNavigate('reservas')}>Nueva reserva <span>+</span></button></div>
      <div className="stat-grid">
        <StatCard label="Reservas activas" value="—" detail="Conecta el servicio de reservas" tone="blue" icon="calendar" />
        <StatCard label="Habitaciones disponibles" value="—" detail="Consulta por sucursal" tone="green" icon="bed" />
        <StatCard label="Sucursales conectadas" value="—" detail="Estado de los nodos" tone="orange" icon="pin" />
      </div>
      <div className="dashboard-grid">
        <section className="panel welcome-panel"><div className="panel-header"><div><span className="eyebrow eyebrow-dark">ACCESO RAPIDO</span><h2>Gestiona tu hotel</h2></div><span className="panel-kicker">{session.roles[0]}</span></div><div className="quick-grid"><QuickAction icon="calendar" title="Reservas" text="Revisa y crea reservas" onClick={() => onNavigate('reservas')} /><QuickAction icon="bed" title="Habitaciones" text="Consulta disponibilidad" onClick={() => onNavigate('habitaciones')} /><QuickAction icon="pin" title="Sucursales" text="Explora tus sedes" onClick={() => onNavigate('sucursales')} />{isAdmin && <QuickAction icon="users" title="Usuarios" text="Administra accesos" onClick={() => onNavigate('usuarios')} />}</div></section>
        <section className="panel status-panel"><div className="panel-header"><div><span className="eyebrow eyebrow-dark">SISTEMA</span><h2>Estado de servicios</h2></div><span className="live-badge"><span /> En linea</span></div><div className="service-list"><ServiceStatus name="API Gateway" detail="Autenticacion y rutas" /><ServiceStatus name="Usuario servicio" detail="Identidades y roles" /><ServiceStatus name="Reserva servicio" detail="Coordinacion de reservas" /></div></section>
      </div>
    </div>
  )
}

function StatCard({ label, value, detail, tone, icon }) { return <div className={`stat-card ${tone}`}><div className="stat-top"><span>{label}</span><span className={`card-icon icon-${icon}`} /></div><strong>{value}</strong><small>{detail}</small></div> }
function QuickAction({ icon, title, text, onClick }) { return <button className="quick-action" onClick={onClick}><span className={`card-icon icon-${icon}`} /><span><strong>{title}</strong><small>{text}</small></span><b>→</b></button> }
function ServiceStatus({ name, detail }) { return <div className="service-row"><span className="service-check">✓</span><span><strong>{name}</strong><small>{detail}</small></span><em>Operativo</em></div> }

export default DashboardPage
