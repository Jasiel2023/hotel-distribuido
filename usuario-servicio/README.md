# Usuarios: persistencia y servicios de dominio

Este modulo contiene las entidades `Usuario`, `Cuenta` y `Rol`, sus repositorios, migraciones
PostgreSQL, DTO y `UsuarioService`. **No dispone de endpoints, login, JWT ni autenticacion HTTP.**
No hay cuentas ni credenciales iniciales: la segunda migracion inserta solo tres roles.

`UsuarioService.crearUsuario` recibe una clave sin procesar, exige un administrador activo y la
codifica con BCrypt (coste 12) antes de crear `Cuenta`. No se registra ni devuelve la clave o el
hash. Solo se aceptan claves de al menos 12 caracteres y un maximo de 72 bytes UTF-8. Los
valores con formato de hash BCrypt se rechazan como entrada de `crearUsuario`. El constructor
interno de `Cuenta` comprueba **solo el formato** de un hash, no su validez criptografica; la
creacion de credenciales debe pasar por `UsuarioService`. Evitar logs y serializacion del DTO
de entrada: ocultar `clave` en `toString()` no protege ante otros serializadores.

Las escrituras administrativas bloquean en PostgreSQL primero la fila del rol ADMINISTRADOR,
luego las filas Usuario y Cuenta del actor, y por ultimo Usuario y Cuenta del destino (si son
distintos). Las escrituras del perfil propio bloquean Usuario y Cuenta del actor, sin tomar el
bloqueo global de rol. Toda revocacion por el servicio toma los mismos bloqueos del usuario
afectado, por lo que una escritura autorizada que ya tiene esos bloqueos confirma antes de la
revocacion, o espera y vuelve a evaluar permisos tras ella. Los bloqueos viven hasta el commit;
son compartidos por instancias que usan el mismo PostgreSQL. La proteccion del ultimo
administrador esta centralizada en el servicio, **no** protege escrituras JPA o SQL que lo
eviten. Mantener siempre el orden indicado en futuras escrituras para evitar deadlocks; las
operaciones de lectura no mantienen esta garantia de serializacion. Las modificaciones exigen
ademas la version correspondiente de usuario o cuenta.

`IdentidadAutenticada` no verifica una firma ni certifica la procedencia de su UUID: es el
contrato para un futuro adaptador JWT, que debe validar firma, emisor, audiencia y expiracion,
construir el actor desde el `sub` verificado, y volver a comprobar rol, estado y titularidad en
el servicio. **Nunca construirlo desde un identificador recibido en un DTO**.
En esta entrega no hay adaptador de entrada y, por tanto, tampoco una ruta publica para ejecutar
las operaciones. El aprovisionamiento seguro del primer administrador requiere una decision
posterior; el servicio no ofrece un atajo para crearlo sin autorizacion. Cambiar correo, cambiar
clave y emitir JWT quedan fuera de este alcance. Los bloqueos no revocan JWT emitidos: esa
politica requerira una decision aparte cuando exista autenticacion.

## Migraciones y bases existentes

Flyway aplica `V1` (esquema) y `V2` (roles) sobre una base **vacia**. Hibernate solo valida el
esquema (`ddl-auto=validate`): no crea ni modifica tablas. Si la base ya contiene objetos creados
anteriormente mediante `ddl-auto=update` y no tiene historial Flyway, el arranque debe fallar.
No activar `baseline-on-migrate` ni alterar esa base sin revisar sus datos y acordar una migracion
de adopcion por separado. Nunca ejecutar `clean` sobre datos reales.

## Pruebas

Las pruebas de dominio sin base de datos se ejecutan con `mvn -f usuario-servicio/pom.xml test`.
Las pruebas JPA, de negocio y de carga de contexto solo se habilitan al proporcionar
`USUARIO_TEST_DATABASE_URL` (URL `jdbc:postgresql:`), `USUARIO_TEST_DATABASE_USERNAME` y
`USUARIO_TEST_DATABASE_PASSWORD`. Ademas es obligatorio `USUARIO_TEST_DATABASE_ID`, cuyo valor
debe coincidir con el comentario de la propia base (`COMMENT ON DATABASE ... IS ...`). Asignar
esa marca manualmente **solo despues de verificar que la base es temporal y aislada**. Un
`ApplicationContextInitializer` consulta esa identidad con una conexion de solo lectura ANTES
de inicializar Flyway o escribir datos. Un ID ausente o incorrecto detiene el contexto. La base
puede estar vacia o tener ya V1/V2 aplicadas; nunca apuntar a datos reales. No se usa H2 ni se
crea infraestructura automaticamente. Usar Java 21 para compilar.

Las pruebas de negocio crean administradores con credenciales aleatorias solo en la base de
pruebas; no se crean cuentas predeterminadas en la aplicacion. Las pruebas normales se revierten
al terminar cada transaccion; la prueba de concurrencia elimina exclusivamente su propia cuenta
y usuario temporal para poder comprobar dos transacciones simultaneas.
