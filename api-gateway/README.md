# API Gateway

El gateway es el unico punto de entrada HTTP del sistema. Enruta las solicitudes hacia los microservicios y valida los tokens JWT antes de permitir el acceso a las rutas protegidas.

## Ejecutar localmente

```bash
./mvnw spring-boot:run
```

Variables relevantes:

```text
SERVER_PORT=8080
JWT_SECRET=una-clave-local-de-al-menos-32-bytes
JWT_ISSUER=hotel-distribuido
JWT_AUDIENCE=hotel-api
CORS_ALLOWED_ORIGINS=http://localhost:3000
USUARIO_SERVICE_URL=http://localhost:8081
HABITACION_SERVICE_URL=http://localhost:8082
RESERVA_SERVICE_URL=http://localhost:8083
```

La clave mostrada por defecto solo sirve para desarrollo local. En un entorno real debe inyectarse mediante un gestor de secretos y debe coincidir con la clave usada por el emisor del JWT.

## Rutas de seguridad

- `POST /api/auth/login`: publica y reenviada a `usuario-servicio`.
- `GET /api/habitaciones/**`: publica en la primera version.
- Escritura en `/api/habitaciones/**`: requiere `ADMINISTRADOR`.
- `GET /api/sucursales/**`: publico; escritura requiere `ADMINISTRADOR`.
- `/api/reservas/**`: requiere `CLIENTE`, `RECEPCIONISTA` o `ADMINISTRADOR`.
- `/api/usuarios/**`: requiere autenticacion.

Los unicos roles permitidos actualmente son `CLIENTE`, `RECEPCIONISTA` y `ADMINISTRADOR`. `Sucursal` es una entidad logica y no tiene un microservicio independiente en esta fase.
