# Especificaciones del API Gateway y autenticacion

## 1. Contexto tecnico

- Framework: Spring Boot.
- Gateway: Spring Cloud Gateway Server Web MVC.
- Seguridad: Spring Security con tokens Bearer JWT.
- Puerto local por defecto: `8080`.
- Los servicios internos se localizaran mediante URLs configurables.
- La configuracion se realizara con propiedades y variables de entorno.

## 2. Correspondencia con el diagrama de clases

El diagrama de clases define `Cuenta`, `Usuario` y `Rol` como las clases que participan en la autenticacion:

| Clase del diagrama | Responsabilidad | Uso en el gateway |
| --- | --- | --- |
| `Cuenta` | Correo y clave de acceso | El gateway no recibe ni almacena la clave; el servicio de usuarios valida las credenciales. |
| `Usuario` | Identidad, nombre, apellido y cedula | Su identificador se representa en el claim `sub`. |
| `Rol` | Nombre del perfil autorizado | Se convierte en una autoridad para las reglas de seguridad. |
| `Reserva` | Operacion de reserva | El gateway protege sus endpoints, pero no aplica su logica de negocio. |
| `Sucursal` | Ubicacion logica del hotel | El gateway enruta sus endpoints; no es un microservicio independiente en esta etapa. |
| `Habitacion` | Recurso reservable | El gateway solo enruta y protege sus operaciones. |

Aunque el diagrama muestra `Cuenta` relacionada con `Usuario`, la implementacion debe garantizar como minimo una cuenta activa por usuario y un correo unico. `clave` debe ser un hash generado con un algoritmo de contrasenas como BCrypt o Argon2.

## 3. Roles permitidos

En la primera version solo se admiten estos roles:

| Rol | Alcance |
| --- | --- |
| `CLIENTE` | Consultar disponibilidad y gestionar sus propias reservas. |
| `RECEPCIONISTA` | Gestionar reservas en nombre de clientes y consultar habitaciones y sucursales. |
| `ADMINISTRADOR` | Administrar usuarios, habitaciones, sucursales y reservas segun los endpoints autorizados. |

Un JWT con cualquier otro rol debe rechazarse o considerarse sin permisos. No se deben crear roles adicionales en el gateway sin actualizar primero la constitucion y las especificaciones.

## 4. Flujo de autenticacion

```text
Frontend -> POST /api/auth/login -> usuario-servicio
Frontend <- access token JWT -------------|
Frontend -> Authorization: Bearer JWT -> api-gateway
Gateway -> valida firma, expiracion y claims
Gateway -> reenvia la solicitud al microservicio autorizado
```

El servicio de usuarios sera responsable de verificar las credenciales y emitir el token. El gateway sera responsable de validar el token en cada solicitud protegida. En desarrollo se podra utilizar una clave HMAC mediante variable de entorno; no se debe guardar la clave en el repositorio.

## 5. Claims requeridos del JWT

El token debera contener, como minimo:

```json
{
  "sub": "identificador-del-usuario",
  "roles": ["CLIENTE"],
  "iat": 0,
  "exp": 0
}
```

Se debera documentar el algoritmo de firma, el emisor y la audiencia cuando se implemente el emisor definitivo. Un token sin `sub`, sin roles o expirado debe rechazarse.

## 6. Rutas iniciales

| Ruta | Metodo | Acceso | Destino |
| --- | --- | --- | --- |
| `/api/auth/login` | `POST` | Publico | `usuario-servicio` |
| `/api/usuarios/**` | Cualquiera | Autenticado | `usuario-servicio` |
| `/api/habitaciones/**` | `GET` | Publico o autenticado segun caso de uso | `habitacion-servicio` |
| `/api/habitaciones/**` | Escritura | `ADMINISTRADOR` | `habitacion-servicio` |
| `/api/reservas/**` | `GET`, `POST`, `DELETE` | `CLIENTE` o `ADMINISTRADOR` | `reserva-servicio` |
| `/api/sucursales/**` | `GET` | Publico; escritura requiere `ADMINISTRADOR` | Servicio que gestione el catalogo de sucursales |
| cualquier otra ruta | Cualquiera | Denegada por defecto | Ninguno |

Los permisos finales deben ajustarse cuando los contratos de los microservicios esten definidos. No se deben usar reglas amplias como permitir todo en produccion.

## 7. Respuestas de seguridad

El gateway debe devolver:

- `401 Unauthorized`: falta el token, es invalido o esta expirado.
- `403 Forbidden`: el token es valido, pero el rol no tiene permiso.
- `404 Not Found`: la ruta no existe o no tiene destino configurado.
- `502 Bad Gateway`: el servicio interno no esta disponible.

La respuesta de error debe tener un formato JSON consistente, por ejemplo:

```json
{
  "status": 401,
  "error": "UNAUTHORIZED",
  "message": "Token ausente o invalido",
  "path": "/api/reservas"
}
```

## 8. Requisitos no funcionales

- No registrar contrasenas, tokens completos ni claves secretas.
- Configurar timeouts para las llamadas a servicios internos.
- Mantener CORS restringido a los origenes del frontend.
- Propagar un identificador de correlacion por solicitud.
- Mantener el gateway sin estado en la Fase 1.
- No usar Redis para sesiones hasta definir una necesidad concreta.
- La autenticacion debe poder probarse sin depender de RabbitMQ ni de Lamport.
- `Sucursal` se trata como entidad logica; no se crea un microservicio adicional solo para ella en esta fase.

## 9. Fuera de alcance de esta fase

- Eleccion de lider.
- Exclusión mutua.
- Sincronizacion de relojes.
- Reloj logico de Lamport.
- Persistencia de reservas.
- Logica de disponibilidad de habitaciones.
