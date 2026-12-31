# Usuario Servicio

Servicio responsable de usuarios, cuentas, roles y emision de tokens JWT.

## Autenticacion

`POST /api/auth/login` es la unica ruta publica de este servicio.

Request:

```json
{"correo":"admin@hotel.local","clave":"Admin123456!"}
```

Cuenta demo para desarrollo local:

- Correo: `admin@hotel.local`
- Clave: `Admin123456!`
- Rol: `ADMINISTRADOR`

Estas credenciales son solo para el entorno local compartido y no deben usarse en produccion.

Response:

```json
{
  "accessToken": "eyJ...",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "usuario": {
    "id": "uuid",
    "nombre": "Administrador",
    "roles": ["ADMINISTRADOR"]
  }
}
```

El servicio firma JWT con HS256 usando `JWT_SECRET`, `JWT_ISSUER` y `JWT_AUDIENCE`.
El gateway debe utilizar exactamente los mismos valores. `JWT_SECRET` debe tener al menos
32 bytes y debe proporcionarse externamente en entornos reales.

No se usa Redis en este servicio ni durante el login. Redis pertenece a los servicios que
necesitan coordinacion distribuida, como `reserva-servicio`.

## Usuarios

Todas las rutas `/api/usuarios/**` requieren un JWT valido.

| Metodo | Ruta | Operacion |
| --- | --- | --- |
| GET | `/api/usuarios/me` | Perfil propio activo |
| PATCH | `/api/usuarios/me` | Editar perfil propio |
| GET | `/api/usuarios/{id}` | Consultar usuario autorizado |
| GET | `/api/usuarios` | Listar usuarios, solo administrador |
| POST | `/api/usuarios` | Crear usuario, solo administrador |
| PATCH | `/api/usuarios/{id}` | Actualizar usuario, solo administrador |
| PATCH | `/api/usuarios/{id}/rol` | Cambiar rol, solo administrador |
| PATCH | `/api/usuarios/{id}/estado` | Cambiar estado, solo administrador |

No hay autorregistro. En entornos reales, la primera cuenta debe aprovisionarse mediante un
procedimiento administrativo seguro.

## Ejecucion

Con Docker Compose, el usuario y el gateway reciben el mismo secreto de desarrollo por defecto.
Para usar un secreto propio:

```bash
export JWT_SECRET="cambia-este-secreto-por-uno-de-32-bytes-o-mas"
docker compose up --build
```

La base PostgreSQL de usuarios se migra con Flyway. No se debe ejecutar `clean` sobre una base
con datos reales ni usar el secreto de desarrollo en produccion.
