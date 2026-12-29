# Persistencia de usuarios (entrega 1)

Este modulo contiene exclusivamente las entidades `Usuario`, `Cuenta` y `Rol`, sus repositorios
y migraciones PostgreSQL. No dispone de endpoints, registro ni autenticacion. `Cuenta.claveHash`
solo acepta valores con formato BCrypt; la generacion y verificacion del hash quedan para otra
entrega. No hay cuentas ni credenciales iniciales: la segunda migracion inserta solo tres roles.

## Migraciones y bases existentes

Flyway aplica `V1` (esquema) y `V2` (roles) sobre una base **vacia**. Hibernate solo valida el
esquema (`ddl-auto=validate`): no crea ni modifica tablas. Si la base ya contiene objetos creados
anteriormente mediante `ddl-auto=update` y no tiene historial Flyway, el arranque debe fallar.
No activar `baseline-on-migrate` ni alterar esa base sin revisar sus datos y acordar una migracion
de adopcion por separado. Nunca ejecutar `clean` sobre datos reales.

## Pruebas

Las pruebas de dominio sin base de datos se ejecutan con `mvn -f usuario-servicio/pom.xml test`.
Las pruebas JPA y de carga de contexto solo se habilitan al proporcionar
`USUARIO_TEST_DATABASE_URL` (URL `jdbc:postgresql:`), `USUARIO_TEST_DATABASE_USERNAME` y
`USUARIO_TEST_DATABASE_PASSWORD`. Deben apuntar a una base PostgreSQL **de pruebas, vacia y
aislada**; Flyway creara el esquema y los roles. No se usa H2 ni se crea infraestructura de forma
automatica. Usar Java 21 para compilar.
