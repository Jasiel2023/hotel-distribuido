# Tareas

## Fase 1: Gateway y autenticacion

- [x] Revisar el `Diagrama.png` y validar las relaciones `Cuenta`, `Usuario` y `Rol` para autenticacion.
- [ ] Confirmar con los equipos los endpoints reales de cada microservicio.
- [x] Agregar la dependencia de validacion de JWT al `pom.xml`.
- [x] Definir propiedades externas para issuer, audience y clave de firma.
- [x] Crear la configuracion de Spring Security.
- [x] Configurar el endpoint publico `POST /api/auth/login`.
- [x] Configurar validacion de tokens Bearer JWT.
- [x] Rechazar tokens ausentes, invalidos y expirados con `401`.
- [x] Aplicar autorizacion por roles con respuesta `403`.
- [x] Configurar CORS para el frontend.
- [ ] Configurar timeouts y respuestas `502` para servicios no disponibles.
- [x] Agregar identificador de correlacion por solicitud.
- [ ] Revisar que ningun log exponga tokens, contrasenas o secretos.
- [x] Crear pruebas de rutas publicas y protegidas.
- [x] Crear pruebas de roles `CLIENTE`, `RECEPCIONISTA` y `ADMINISTRADOR`.
- [x] Rechazar roles distintos de `CLIENTE`, `RECEPCIONISTA` y `ADMINISTRADOR`.
- [ ] Definir y probar las rutas de consulta y administracion de `Sucursal`.
- [ ] Verificar que las claves de `Cuenta` se manejen como hashes y nunca se expongan al gateway.
- [ ] Crear pruebas de errores `401`, `403`, `404` y `502`.
- [ ] Validar la ejecucion local y en Docker.
- [ ] Actualizar el README del gateway con variables y comandos.

## Criterios de aceptacion de la Fase 1

- [x] Una solicitud sin token no accede a una ruta protegida.
- [x] Una solicitud con token valido puede acceder segun su rol.
- [ ] Un token expirado o manipulado siempre es rechazado.
- [x] El login no requiere un token previo.
- [x] El gateway no almacena contrasenas.
- [x] El gateway no contiene logica de negocio de reservas.
- [x] Las pruebas automatizadas pasan.

## Fase 2: Lamport, posterior

- [ ] Definir eventos que requieren orden logico.
- [ ] Crear el algoritmo en `common-shared`.
- [ ] Crear pruebas unitarias del reloj logico.
- [ ] Definir mensajes y nodos participantes.
- [ ] Integrar Lamport en el servicio de reservas.
- [ ] Probar concurrencia y orden de eventos.
