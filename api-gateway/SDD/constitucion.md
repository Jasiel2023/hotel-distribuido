# Constitucion del API Gateway

## 1. Proposito

El `api-gateway` sera el unico punto de entrada HTTP del sistema hotel-distribuido. Centralizara el enrutamiento, la validacion de autenticacion, la autorizacion basica, los errores de acceso y las politicas comunes de entrada.

El gateway no sera propietario de las entidades de negocio. Usuarios, habitaciones, sucursales y reservas continuaran perteneciendo a sus respectivos microservicios.

## 2. Relacion con el diagrama de clases

El modelo de dominio de referencia se encuentra en [`Diagrama.png`](../../Diagrama.png). Para esta fase, el gateway solo interactua indirectamente con las clases del modelo:

- `Cuenta`: representa las credenciales usadas durante el inicio de sesion. El campo `clave` debe persistirse como hash y nunca como texto plano.
- `Usuario`: representa la identidad del propietario de la cuenta y sera el sujeto (`sub`) del token.
- `Rol`: define las autoridades que el gateway utilizara para proteger las rutas.
- `Reserva`, `Sucursal`, `Habitacion`, `TipoHabitacion` y `EstadoHabitacion`: pertenecen a los microservicios de negocio; el gateway no los persiste ni implementa sus reglas.

La relacion conceptual de autenticacion sera `Cuenta -> Usuario -> Rol`. El gateway recibira la identidad y el rol en los claims del JWT, pero no duplicara estas entidades en su propia base de datos.

Durante esta etapa se reconoceran tres roles: `CLIENTE`, `RECEPCIONISTA` y `ADMINISTRADOR`. No se implementaran roles de gerente, empleado, coordinador ni otros perfiles hasta que se amplie formalmente el alcance.

## 3. Alcance por fases

### Fase 1: Gateway y autenticacion

- Enrutar solicitudes hacia los microservicios.
- Permitir publicamente el endpoint de inicio de sesion.
- Validar tokens JWT en las rutas protegidas.
- Aplicar autorizacion por roles.
- Propagar la identidad autenticada a los servicios internos de forma controlada.
- Devolver respuestas de error consistentes.
- Agregar pruebas unitarias y de integracion del gateway.

La emision y validacion de credenciales de usuario pertenece al dominio de usuarios. El gateway valida el token y protege las rutas, pero no debe guardar contrasenas ni convertirse en una segunda base de usuarios.

### Fase 2: Lamport

Esta fase se realizara despues de terminar y validar la Fase 1. Incluir el reloj logico de Lamport en la primera fase queda prohibido salvo que una dependencia tecnica concreta lo requiera.

En la Fase 2 se definira el contrato de mensajes, el identificador del nodo, la propagacion de marcas logicas y la integracion con los algoritmos distribuidos de reservas.

## 4. Principios obligatorios

- El frontend nunca se conectara directamente a un microservicio.
- Las rutas internas no se expondran publicamente sin una razon documentada.
- El gateway no contendra logica de reserva, disponibilidad ni persistencia de negocio.
- Las credenciales y secretos se recibiran mediante variables de entorno.
- Los tokens no se registraran completos en logs.
- Toda ruta nueva debe declarar si es publica o protegida y que roles requiere.
- Los cambios de autenticacion deben incluir pruebas.
- La configuracion local no debe confundirse con una configuracion segura de produccion.

## 5. Criterio de terminado de la Fase 1

La fase se considerara terminada cuando el gateway pueda iniciar, enrutar las rutas configuradas, rechazar solicitudes sin token, rechazar tokens invalidos o expirados, permitir solicitudes con roles validos y superar las pruebas definidas en `tareas.md`.
