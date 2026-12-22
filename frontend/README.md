# Frontend modular

Es una sola aplicacion web, organizada por modulos de negocio para que cada integrante trabaje en su propia carpeta.

```text
src/
  app/                         composicion global y layout
  modules/
    auth/                      login, sesion y permisos
    usuarios/                  perfiles y administracion de usuarios
    habitaciones/              catalogo y disponibilidad
    reservas/                  crear, consultar y cancelar reservas
    sucursales/                sucursales y estado de nodos
  shared/
    api/                       cliente HTTP y configuracion comun
    components/                componentes visuales reutilizables
```

Cada modulo puede crecer con la misma estructura:

```text
modules/reservas/
  components/
  hooks/
  pages/
  services/
  reservationRoutes.jsx
```

Reglas de colaboracion:

- Un integrante modifica principalmente su carpeta dentro de `modules`.
- La composicion de pantallas se hace en `src/app`.
- Los componentes genericos van en `shared` solo si realmente se reutilizan.
- Las llamadas HTTP de un dominio deben vivir en el `services` de ese modulo.
- No importar componentes internos de otro modulo; usar `shared` o contratos definidos.
- Las rutas y permisos se agregan de forma centralizada, pero la vista permanece en su modulo.
