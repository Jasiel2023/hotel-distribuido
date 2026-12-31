# Plan de desarrollo

## Fase 1: API Gateway y autenticacion

### Etapa 1: Preparacion

1. Revisar `Diagrama.png` y confirmar que `Cuenta`, `Usuario` y `Rol` son las clases de identidad y autorizacion.
2. Confirmar las rutas y contratos provisionales de los microservicios.
3. Agregar las dependencias de Spring Security y validacion JWT necesarias.
4. Definir propiedades para puerto, URLs internas, emisor, audiencia y clave de firma.
5. Separar configuracion local de secretos mediante variables de entorno.

### Etapa 2: Enrutamiento

1. Mantener las rutas de usuarios, habitaciones y reservas.
2. Configurar los destinos para ejecucion local y Docker.
3. Configurar timeouts y manejo de servicio no disponible.
4. Verificar que el frontend solo consuma el gateway.

### Etapa 3: Seguridad

1. Crear la cadena de seguridad del gateway.
2. Permitir solo el endpoint de login sin autenticacion.
3. Configurar el filtro Bearer JWT.
4. Validar firma, expiracion, emisor y audiencia.
5. Mapear los claims de roles a autoridades de Spring Security.
6. Aplicar reglas de autorizacion por ruta y metodo HTTP.
7. Crear respuestas JSON para `401` y `403`.

### Etapa 4: Robustez y pruebas

1. Agregar correlacion de solicitudes sin exponer secretos.
2. Configurar CORS para el frontend.
3. Probar login, token valido, token expirado, token invalido y roles insuficientes.
4. Probar el enrutamiento con servicios disponibles y no disponibles.
5. Ejecutar compilacion y pruebas del modulo.

## Fase 2: Lamport

La Fase 2 comenzara solo cuando la Fase 1 este terminada.

1. Definir que eventos del sistema necesitan orden logico.
2. Definir el contrato de `LamportMessage`.
3. Implementar `LamportClock` en `common-shared`.
4. Probar las reglas de incremento, envio y recepcion.
5. Definir los nodos que participaran en el algoritmo.
6. Integrar Lamport en reservas, no en la autenticacion del gateway.
