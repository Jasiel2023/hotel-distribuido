# Usuarios: persistencia, servicios de dominio y API REST

Este modulo contiene las entidades `Usuario`, `Cuenta` y `Rol`, sus repositorios, migraciones
PostgreSQL, DTO, `UsuarioService`, `AuthService`, validacion JWT entrante y controladores REST
de usuarios. **No dispone de login HTTP:** `POST /api/auth/login` permanece cerrado hasta que
se implemente su controlador definitivo; tampoco hay autorregistro ni bootstrap administrativo.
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

`AuthService.login(LoginRequest(correo, clave))` normaliza el correo, consulta `Cuenta` y
comprueba la clave con BCrypt incluso si la cuenta no existe (hash ficticio calculado una vez
al iniciar). El limite de 72 bytes UTF-8 es comun a alta y login; una clave mayor se rechaza
sin compararla con el hash real. Cuenta inexistente, clave incorrecta, datos invalidos y cuenta
suspendida reciben el mismo error generico; esto reduce una diferencia de coste BCrypt,
**no garantiza tiempos constantes** de base de datos ni sustituye limitacion distribuida de
intentos al exponer HTTP. No crea usuarios ni modifica credenciales. `LoginResponse` tiene
`accessToken`, `tokenType=Bearer`, `expiresIn=900` y
`usuario {id, nombre, roles[]}`; `toString()` oculta el token, pero no registrar ni serializar
tokens, contrasenas o hashes fuera de la respuesta de login al cliente autorizado.

La clave de firma HS256 se obtiene **solo** de `JWT_SECRET` (sin valor por defecto y minimo
32 bytes UTF-8); generarla aleatoriamente en un gestor de secretos. `JWT_ISSUER` y
`JWT_AUDIENCE` tienen valores de desarrollo `hotel-distribuido` y `hotel-api`. El Gateway debe
configurarse con exactamente la misma clave, issuer y audience: su clave de desarrollo incluida
en otra rama no se debe usar en produccion. Los claims emitidos son `sub` (UUID del usuario),
`roles` (arreglo de nombres reales desde PostgreSQL, sin `ROLE_`), `iss`, `aud`, `iat` y `exp`.
No hay refresh token. La emision no valida ni revoca JWT anteriores: la vigencia nominal es
15 minutos y la politica de revocacion en otros servicios requiere coordinacion.

Durante login, la busqueda y BCrypt se realizan sin bloqueos. Tras una coincidencia, una
transaccion de escritura bloquea Usuario y luego Cuenta, refresca ambos desde PostgreSQL
y vuelve a comprobar el hash, el estado y el rol antes de firmar. Si el hash cambio se rechaza
sin volver a ejecutar BCrypt bajo bloqueo. Las escrituras de `UsuarioService` usan el mismo
orden sobre esas filas (con bloqueo previo adicional del rol administrador); asi la emision
confirmada se ordena antes o despues de la revocacion confirmada, incluso entre instancias.
No se toma el bloqueo global del rol durante login y no se mantienen locks mientras BCrypt
trabaja. Esta garantia depende de que las escrituras respeten el protocolo; SQL/JPA externo
puede eludirlo. Un token entregado antes de la revocacion sigue vigente hasta su expiracion y
otros microservicios necesitan una politica explicita de revocacion. El Gateway debe recibir
la misma clave externa; las pruebas actuales replican su decodificador, no lo arrancan.

`IdentidadAutenticada` no verifica una firma ni certifica la procedencia de su UUID: es el
contrato consumido por `IdentidadJwtAdapter`, que lee el `JwtAuthenticationToken` instalado por
Spring Security despues de validar firma, emisor, audiencia y tiempo. El adaptador nunca toma
el actor de un DTO, parametro o cabecera (`X-User-Id` no tiene autoridad). El filtro permite
autenticar `/api/usuarios/**` y deniega las demas rutas por defecto. `UsuarioController`
delega en `UsuarioService` y no confia en el rol del token para autorizar operaciones.
La autenticacion del filtro no sustituye los controles de estado,
rol y titularidad de `UsuarioService`: un JWT ya emitido puede seguir siendo valido tras una
revocacion, pero las operaciones que usen el servicio volveran a consultar PostgreSQL.
El aprovisionamiento seguro del primer administrador requiere una decision
posterior; el servicio no ofrece un atajo para crearlo sin autorizacion. Cambiar correo, cambiar
clave y emitir refresh tokens quedan fuera de este alcance. Los bloqueos no revocan JWT emitidos.

`JwtConfig` acepta solo HS256 con `JWT_SECRET` externa (sin secreto por defecto). Ademas del
validador temporal y de `iss` de Spring, exige `aud` configurada, `iat` y `exp` presentes y
coherentes, `sub` UUID canonico y `roles` no vacio con nombres permitidos sin prefijo `ROLE_`.
La expiracion se comprueba sin tolerancia adicional al instante actual; `iat` admite hasta 60 s
de desajuste futuro. Las respuestas 401/403 son JSON sin tokens ni detalles de firma. El Gateway
en otra rama usa el mismo contrato HS256/`iss`/`aud` y el claim `roles`, pero debe configurarse
con la misma clave externa: su clave de desarrollo no sirve para despliegue seguro. El servicio
exige mas claims que el Gateway actual; no se altero su codigo.

**Pendiente antes de exponer login:** limitacion distribuida de intentos para dos o mas instancias.
Una opcion es Redis compartido con contadores atomicos y TTL por cuenta normalizada e IP confiable
del Gateway; evitar correo en claro en claves/logs (usar identificador opaco con clave separada),
aplicar el mismo presupuesto a correos inexistentes, acotar ventanas y definir politica ante
caida de Redis y cabeceras de origen no confiables. No se implementa Redis ni infraestructura
en esta entrega; BCrypt ficticio mitiga tiempos, no frena fuerza bruta distribuida.

## Rutas de usuarios

Todas requieren un JWT valido. El actor se toma solo del principal validado; el servicio
comprueba en PostgreSQL estado, rol y titularidad. No hay rutas para cambio de clave o correo.

| Metodo | Ruta | Operacion |
| --- | --- | --- |
| GET | `/api/usuarios/me` | Perfil propio activo |
| PATCH | `/api/usuarios/me` | Editar perfil propio, con `version` |
| GET | `/api/usuarios/{id}` | Propio o cualquier usuario si es administrador |
| GET | `/api/usuarios` | Administrador; `page` (desde 0) y `size` (1-100, defecto 20) |
| POST | `/api/usuarios` | Administrador; `201`, `Location: /api/usuarios/{id}` |
| PATCH | `/api/usuarios/{id}` | Administrador; datos del usuario con `version` |
| PATCH | `/api/usuarios/{id}/rol` | Administrador; `rol` y `version` |
| PATCH | `/api/usuarios/{id}/estado` | Administrador; `estado` y `versionCuenta` |

Los DTO de entrada usan Jakarta Validation; la politica de clave de hasta 72 bytes UTF-8,
unicidad y versionado se conservan en `UsuarioService`. Nunca se serializa `claveHash` en
`UsuarioResponse`. Los errores devuelven `{status,error,message,path}`: 400 para entrada
invalida, 401 para Bearer ausente/invalido, 403 para permisos insuficientes, 404 para
usuario/ruta inexistente, 405 para metodo no permitido (con `Allow`), 409 para duplicados,
version obsoleta o ultimo administrador y 415 para contenido no soportado. Los 500 devuelven
un mensaje generico; la excepcion se registra en el servidor, sin incluir detalles de SQL ni
secretos en la respuesta. No se habilita registro ni login HTTP.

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

La prueba de contexto y las integraciones de autenticacion requieren ademas `JWT_SECRET`
externa de 32 bytes o mas. Las pruebas de `AuthService` usan la misma base aislada y se
revierten al terminar; las pruebas unitarias de configuracion no necesitan PostgreSQL.
Las pruebas HTTP del Resource Server registran endpoints adicionales **solo en su contexto
de prueba**; junto con las pruebas REST crean y limpian exclusivamente sus propias cuentas
en transacciones confirmadas. Las pruebas REST exigen PostgreSQL de pruebas identificado
por `TestDatabaseGuard`: si no se configura, `verify` falla en vez de omitirlas.

Las pruebas de negocio crean administradores con credenciales aleatorias solo en la base de
pruebas; no se crean cuentas predeterminadas en la aplicacion. Las pruebas normales se revierten
al terminar cada transaccion; la prueba de concurrencia elimina exclusivamente su propia cuenta
y usuario temporal para poder comprobar dos transacciones simultaneas.
