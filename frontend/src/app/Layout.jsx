function Layout({ children }) {
  return (
    <>
      <header>
        <strong>Hotel distribuido</strong>
        <nav aria-label="Navegacion principal">
          <a href="#habitaciones">Habitaciones</a>
          <a href="#reservas">Reservas</a>
          <a href="#usuarios">Usuarios</a>
          <a href="#sucursales">Sucursales</a>
        </nav>
      </header>
      <main>{children}</main>
    </>
  )
}

export default Layout
