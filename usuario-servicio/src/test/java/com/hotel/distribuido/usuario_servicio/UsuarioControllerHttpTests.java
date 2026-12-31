package com.hotel.distribuido.usuario_servicio;

import com.hotel.distribuido.usuario_servicio.dto.ActualizarPerfilRequest;
import com.hotel.distribuido.usuario_servicio.dto.ActualizarUsuarioAdminRequest;
import com.hotel.distribuido.usuario_servicio.dto.CambiarEstadoCuentaRequest;
import com.hotel.distribuido.usuario_servicio.dto.CambiarRolRequest;
import com.hotel.distribuido.usuario_servicio.dto.CrearUsuarioRequest;
import com.hotel.distribuido.usuario_servicio.dto.LoginRequest;
import com.hotel.distribuido.usuario_servicio.model.Cuenta;
import com.hotel.distribuido.usuario_servicio.model.EstadoCuenta;
import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import com.hotel.distribuido.usuario_servicio.model.Usuario;
import com.hotel.distribuido.usuario_servicio.repository.CuentaRepository;
import com.hotel.distribuido.usuario_servicio.repository.RolRepository;
import com.hotel.distribuido.usuario_servicio.repository.UsuarioRepository;
import com.hotel.distribuido.usuario_servicio.service.AuthService;
import com.hotel.distribuido.usuario_servicio.service.IdentidadAutenticada;
import com.hotel.distribuido.usuario_servicio.service.UsuarioService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.isEmptyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@EnabledIfEnvironmentVariable(named = "USUARIO_TEST_DATABASE_URL", matches = "jdbc:postgresql:.*")
class UsuarioControllerHttpTests {

    private static final String BASE = "/api/usuarios";

    @DynamicPropertySource
    static void baseDeDatosDePrueba(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("USUARIO_TEST_DATABASE_URL"));
        properties.add("spring.datasource.username", () -> System.getenv("USUARIO_TEST_DATABASE_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("USUARIO_TEST_DATABASE_PASSWORD"));
    }

    @Autowired private MockMvc mvc;
    @Autowired private AuthService auth;
    @MockitoSpyBean private UsuarioService servicio;
    @Autowired private JwtEncoder encoder;
    @Autowired private PasswordEncoder codificador;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private CuentaRepository cuentas;
    @Autowired private RolRepository roles;
    @Autowired private TransactionTemplate transacciones;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper json;

    private final List<UUID[]> actores = new ArrayList<>();
    private final List<String> correosCreados = new ArrayList<>();
    private final Map<UUID, String[]> credenciales = new HashMap<>();
    private UUID admin;
    private UUID cliente;
    private UUID recepcionista;

    @BeforeEach
    void prepararActoresConfirmados() {
        admin = crearActor(NombreRol.ADMINISTRADOR);
        cliente = crearActor(NombreRol.CLIENTE);
        recepcionista = crearActor(NombreRol.RECEPCIONISTA);
    }

    @AfterEach
    void limpiarSoloDatosDeEstaPrueba() {
        transacciones.executeWithoutResult(estado -> {
            for (String correo : correosCreados) {
                cuentas.findByCorreo(correo).ifPresent(cuenta -> {
                    assertEquals(1, jdbc.update("DELETE FROM cuentas WHERE id = ?", cuenta.getId()));
                    assertEquals(1, jdbc.update("DELETE FROM usuarios WHERE id = ?", cuenta.getUsuario().getId()));
                });
            }
            for (UUID[] ids : actores) {
                assertEquals(1, jdbc.update("DELETE FROM cuentas WHERE id = ?", ids[1]));
                assertEquals(1, jdbc.update("DELETE FROM usuarios WHERE id = ?", ids[0]));
            }
        });
    }

    @Test
    void peticionSinJwtOConFirmaYExpiracionIncorrectasDa401() throws Exception {
        mvc.perform(get(BASE + "/me").header("X-User-Id", admin.toString()))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
        String jwt = token(cliente);
        String[] partes = jwt.split("\\.");
        String alterado = partes[0] + "." + partes[1] + "."
                + (partes[2].charAt(0) == 'A' ? 'B' : 'A') + partes[2].substring(1);
        mvc.perform(get(BASE + "/me").header("Authorization", "Bearer " + alterado))
                .andExpect(status().isUnauthorized());
        Instant ahora = Instant.now();
        String expirado = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().subject(cliente.toString()).claim("roles", List.of("CLIENTE"))
                        .issuer("hotel-distribuido").audience(List.of("hotel-api"))
                        .issuedAt(ahora.minusSeconds(1800)).expiresAt(ahora.minusSeconds(900))
                        .build())).getTokenValue();
        mvc.perform(get(BASE + "/me").header("Authorization", "Bearer " + expirado))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void perfilPropioYTitularidadRealesNoDependenDeCabeceras() throws Exception {
        mvc.perform(get(BASE + "/me").header("Authorization", bearer(cliente))
                        .header("X-User-Id", admin.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(cliente.toString()))
                .andExpect(jsonPath("$.rol").value("CLIENTE"))
                .andExpect(jsonPath("$.claveHash").doesNotExist());
        mvc.perform(get(BASE + "/" + cliente).header("Authorization", bearer(cliente)))
                .andExpect(status().isOk());
        mvc.perform(get(BASE + "/" + admin).header("Authorization", bearer(cliente)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("NO_AUTORIZADO"));
        mvc.perform(get(BASE + "/" + cliente).header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mvc.perform(get(BASE + "/" + UUID.randomUUID()).header("Authorization", bearer(admin)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void perfilSeActualizaSinPoderCambiarRolYRechazaVersionAntigua() throws Exception {
        long version = version(cliente);
        String cuerpo = "{\"nombre\":\"Nuevo\",\"apellido\":\"Cliente\",\"cedula\":null,"
                + "\"version\":" + version + ",\"rol\":\"ADMINISTRADOR\"}";
        mvc.perform(patch(BASE + "/me").header("Authorization", bearer(cliente))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Nuevo"))
                .andExpect(jsonPath("$.rol").value("CLIENTE"));
        mvc.perform(patch(BASE + "/me").header("Authorization", bearer(cliente))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("VERSION_DESACTUALIZADA"));
    }

    @Test
    void listadoPaginadoSoloAdministradorYParametrosInvalidosDan400() throws Exception {
        mvc.perform(get(BASE).header("Authorization", bearer(admin)).param("page", "0").param("size", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(3));
        mvc.perform(get(BASE).header("Authorization", bearer(cliente)))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE).header("Authorization", bearer(recepcionista)))
                .andExpect(status().isForbidden());
        for (String size : List.of("0", "101", "-1")) {
            assertError(mvc.perform(get(BASE).header("Authorization", bearer(admin)).param("size", size)),
                    400, "DATOS_INVALIDOS", BASE);
        }
        for (String page : List.of("-1", "no-es-numero")) {
            assertError(mvc.perform(get(BASE).header("Authorization", bearer(admin)).param("page", page)),
                    400, "DATOS_INVALIDOS", BASE);
        }
    }

    @Test
    void altaSoloAdministrativaDevuelve201LocationYNoExponeHash() throws Exception {
        String correo = "alta-http-" + UUID.randomUUID() + "@ejemplo.test";
        correosCreados.add(correo);
        String clave = UUID.randomUUID().toString();
        String cuerpo = json.writeValueAsString(new CrearUsuarioRequest("Ana", "Alta", "HTTP-1", correo,
                clave, NombreRol.CLIENTE));
        mvc.perform(post(BASE).header("Authorization", bearer(cliente)).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo)).andExpect(status().isForbidden());
        mvc.perform(post(BASE).header("Authorization", bearer(recepcionista)).contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo)).andExpect(status().isForbidden());
        var resultado = mvc.perform(post(BASE).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.rol").value("CLIENTE"))
                .andExpect(jsonPath("$.clave").doesNotExist()).andExpect(jsonPath("$.claveHash").doesNotExist())
                .andExpect(header().string("Location", org.hamcrest.Matchers.startsWith(BASE + "/")))
                .andReturn();
        Cuenta cuenta = cuentas.findByCorreo(correo).orElseThrow();
        assertTrue(codificador.matches(clave, cuenta.getClaveHash()));
        assertFalse(resultado.getResponse().getContentAsString().contains(cuenta.getClaveHash()));
        assertFalse(resultado.getResponse().getContentAsString().contains(clave));
    }

    @Test
    void duplicadosYVersionesAntiguasSeMapeanA409() throws Exception {
        String correo = "repetido-http-" + UUID.randomUUID() + "@ejemplo.test";
        correosCreados.add(correo);
        String clave = UUID.randomUUID().toString();
        String primero = json.writeValueAsString(new CrearUsuarioRequest("Ana", "Alta", "CED-HTTP",
                correo, clave, NombreRol.CLIENTE));
        mvc.perform(post(BASE).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(primero))
                .andExpect(status().isCreated());
        mvc.perform(post(BASE).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(primero))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("CORREO_DUPLICADO"));
        String cedulaRepetida = json.writeValueAsString(new CrearUsuarioRequest("Ana", "Alta", "CED-HTTP",
                "otra-" + correo, clave, NombreRol.CLIENTE));
        mvc.perform(post(BASE).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(cedulaRepetida))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("CEDULA_DUPLICADA"));
    }

    @Test
    void adminActualizaRolYEstadoMientrasOtrosRolesNoPueden() throws Exception {
        String tokenPrevioCliente = bearer(cliente);
        long v = version(cliente);
        String perfil = json.writeValueAsString(new ActualizarUsuarioAdminRequest("Editado", "Cliente", null, v));
        mvc.perform(patch(BASE + "/" + cliente).header("Authorization", bearer(recepcionista))
                        .contentType(MediaType.APPLICATION_JSON).content(perfil))
                .andExpect(status().isForbidden());
        mvc.perform(patch(BASE + "/" + cliente).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(perfil))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Editado"));
        mvc.perform(patch(BASE + "/" + cliente).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(perfil))
                .andExpect(status().isConflict());
        String cambioRol = json.writeValueAsString(new CambiarRolRequest(NombreRol.RECEPCIONISTA, version(cliente)));
        mvc.perform(patch(BASE + "/" + cliente + "/rol").header("Authorization", bearer(cliente))
                        .contentType(MediaType.APPLICATION_JSON).content(cambioRol))
                .andExpect(status().isForbidden());
        mvc.perform(patch(BASE + "/" + cliente + "/rol").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(cambioRol))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("RECEPCIONISTA"));
        mvc.perform(patch(BASE + "/" + cliente + "/rol").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(cambioRol))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("VERSION_DESACTUALIZADA"));

        String estado = json.writeValueAsString(new CambiarEstadoCuentaRequest(EstadoCuenta.SUSPENDIDA,
                versionCuenta(cliente)));
        mvc.perform(patch(BASE + "/" + cliente + "/estado").header("Authorization", bearer(recepcionista))
                        .contentType(MediaType.APPLICATION_JSON).content(estado))
                .andExpect(status().isForbidden());
        mvc.perform(patch(BASE + "/" + cliente + "/estado").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(estado))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("SUSPENDIDA"));
        mvc.perform(patch(BASE + "/" + cliente + "/estado").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(estado))
                .andExpect(status().isConflict());
        mvc.perform(get(BASE + "/me").header("Authorization", tokenPrevioCliente))
                .andExpect(status().isForbidden());
    }

    @Test
    void ultimoAdministradorNoPuedeSuspenderse() throws Exception {
        String estado = json.writeValueAsString(new CambiarEstadoCuentaRequest(EstadoCuenta.SUSPENDIDA,
                versionCuenta(admin)));
        assertError(mvc.perform(patch(BASE + "/" + admin + "/estado").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(estado)),
                409, "ULTIMO_ADMINISTRADOR", BASE + "/" + admin + "/estado");
        String rol = json.writeValueAsString(new CambiarRolRequest(NombreRol.CLIENTE, version(admin)));
        assertError(mvc.perform(patch(BASE + "/" + admin + "/rol").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(rol)),
                409, "ULTIMO_ADMINISTRADOR", BASE + "/" + admin + "/rol");
        mvc.perform(get(BASE + "/me").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("ADMINISTRADOR"))
                .andExpect(jsonPath("$.estado").value("ACTIVA"));
    }

    @Test
    void degradarAdministradorRevocaSuRolAunqueConserveUnJwtValido() throws Exception {
        UUID otroAdmin = crearActor(NombreRol.ADMINISTRADOR);
        String tokenAntiguo = bearer(otroAdmin);
        String rol = json.writeValueAsString(new CambiarRolRequest(NombreRol.CLIENTE, version(otroAdmin)));
        assertError(mvc.perform(patch(BASE + "/" + admin + "/rol")
                        .header("Authorization", bearer(cliente)).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new CambiarRolRequest(NombreRol.ADMINISTRADOR, version(admin))))),
                403, "NO_AUTORIZADO", BASE + "/" + admin + "/rol");
        mvc.perform(get(BASE).header("Authorization", tokenAntiguo)).andExpect(status().isOk());
        mvc.perform(patch(BASE + "/" + otroAdmin + "/rol").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(rol))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("CLIENTE"));
        assertError(mvc.perform(get(BASE).header("Authorization", tokenAntiguo)),
                403, "NO_AUTORIZADO", BASE);
        assertError(mvc.perform(patch(BASE + "/" + admin + "/rol").header("Authorization", tokenAntiguo)
                        .contentType(MediaType.APPLICATION_JSON).content(rol)),
                403, "NO_AUTORIZADO", BASE + "/" + admin + "/rol");
        mvc.perform(get(BASE + "/me").header("Authorization", tokenAntiguo))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("CLIENTE"));
    }

    @Test
    void versionesNegativasNoLleganAlServicio() throws Exception {
        assertError(mvc.perform(patch(BASE + "/me").header("Authorization", bearer(cliente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new ActualizarPerfilRequest("Ana", "Cliente", null, -1L)))),
                400, "DATOS_INVALIDOS", BASE + "/me");
        assertError(mvc.perform(patch(BASE + "/" + cliente).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new ActualizarUsuarioAdminRequest("Ana", "Cliente", null, -1L)))),
                400, "DATOS_INVALIDOS", BASE + "/" + cliente);
        assertError(mvc.perform(patch(BASE + "/" + cliente + "/rol").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new CambiarRolRequest(NombreRol.ADMINISTRADOR, -1L)))),
                400, "DATOS_INVALIDOS", BASE + "/" + cliente + "/rol");
        assertError(mvc.perform(patch(BASE + "/" + cliente + "/estado").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new CambiarEstadoCuentaRequest(EstadoCuenta.SUSPENDIDA, -1L)))),
                400, "DATOS_INVALIDOS", BASE + "/" + cliente + "/estado");
        mvc.perform(get(BASE + "/" + cliente).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("CLIENTE"))
                .andExpect(jsonPath("$.estado").value("ACTIVA"));
    }

    @Test
    void metodoYTipoDeContenidoIncorrectosRespondenJsonUniforme() throws Exception {
        assertError(mvc.perform(put(BASE + "/me").header("Authorization", bearer(cliente))
                        .contentType(MediaType.APPLICATION_JSON).content("{}")),
                405, "METHOD_NOT_ALLOWED", BASE + "/me")
                .andExpect(header().string("Allow", org.hamcrest.Matchers.containsString("GET")));
        assertError(mvc.perform(patch(BASE + "/me").header("Authorization", bearer(cliente))
                        .contentType(MediaType.TEXT_PLAIN).content("clave_hash=NO_EXPONER")),
                415, "UNSUPPORTED_MEDIA_TYPE", BASE + "/me");
    }

    @Test
    void falloInesperadoSeRegistraPeroNoRevelaDetallesEnLaRespuesta() throws Exception {
        String secreto = "SECRETO_SOLO_DE_PRUEBA_" + UUID.randomUUID();
        doThrow(new IllegalStateException("SQLSTATE 23505 clave_hash=" + secreto))
                .when(servicio).consultarPorId(any(IdentidadAutenticada.class), eq(cliente));
        String cuerpo = assertError(mvc.perform(get(BASE + "/me").header("Authorization", bearer(cliente))),
                500, "INTERNAL_SERVER_ERROR", BASE + "/me")
                .andExpect(jsonPath("$.message").value("Error interno del servidor"))
                .andReturn().getResponse().getContentAsString();
        assertFalse(cuerpo.contains(secreto));
        assertFalse(cuerpo.contains("SQLSTATE"));
        assertFalse(cuerpo.contains("clave_hash"));
    }

    @Test
    void dtoMalformadosYSolicitudesInvalidasDevuelvenJson400() throws Exception {
        mvc.perform(patch(BASE + "/me").header("Authorization", bearer(cliente))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"\",\"apellido\":\"X\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("DATOS_INVALIDOS"))
                .andExpect(jsonPath("$.path").value(BASE + "/me"));
        mvc.perform(patch(BASE + "/" + cliente + "/rol").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rol\":\"GERENTE\",\"version\":0}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{mal json"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(BASE + "/no-es-uuid").header("Authorization", bearer(admin)))
                .andExpect(status().isBadRequest());
        mvc.perform(post(BASE).header("Authorization", bearer(admin)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana\",\"apellido\":\"X\",\"correo\":\"mal\","
                                + "\"clave\":\"clave-suficiente\",\"rol\":\"CLIENTE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginEsPublicoPeroLasRutasNoPreparadasPermanecenCerradas() throws Exception {
        assertError(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}")),
                401, "UNAUTHORIZED", "/api/auth/login");
        assertError(mvc.perform(post("/api/auth/login").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{}")),
                401, "UNAUTHORIZED", "/api/auth/login");
        assertError(mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{}")),
                401, "UNAUTHORIZED", BASE);
        assertError(mvc.perform(post("/api/auth/register").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{}")),
                403, "FORBIDDEN", "/api/auth/register");
        assertError(mvc.perform(post(BASE + "/registro").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{}")),
                405, "METHOD_NOT_ALLOWED", BASE + "/registro");
        assertError(mvc.perform(get(BASE + "/" + cliente + "/inventada")
                        .header("Authorization", bearer(admin))),
                404, "NO_ENCONTRADO", BASE + "/" + cliente + "/inventada");
        assertError(mvc.perform(get("/api/otro").header("Authorization", bearer(admin))),
                403, "FORBIDDEN", "/api/otro");
    }

    private ResultActions assertError(ResultActions resultado, int status, String error, String path) throws Exception {
        return resultado.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$", aMapWithSize(4)))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.error").value(error))
                .andExpect(jsonPath("$.message", not(isEmptyString())))
                .andExpect(jsonPath("$.path").value(path));
    }

    private UUID crearActor(NombreRol rol) {
        String correo = "http-" + UUID.randomUUID() + "@ejemplo.test";
        String clave = UUID.randomUUID().toString();
        UUID[] ids = transacciones.execute(estado -> {
            Usuario usuario = new Usuario("Actor", "Prueba", null,
                    roles.findByNombre(rol).orElseThrow());
            Cuenta cuenta = new Cuenta(correo, codificador.encode(clave), usuario);
            usuarios.saveAndFlush(usuario);
            return new UUID[]{usuario.getId(), cuenta.getId()};
        });
        actores.add(ids);
        credenciales.put(ids[0], new String[]{correo, clave});
        return ids[0];
    }

    private String token(UUID id) {
        String[] acceso = credenciales.get(id);
        return auth.login(new LoginRequest(acceso[0], acceso[1])).accessToken();
    }

    private String bearer(UUID id) {
        return "Bearer " + token(id);
    }

    private long version(UUID id) {
        return transacciones.execute(estado -> usuarios.findById(id).orElseThrow().getVersion());
    }

    private long versionCuenta(UUID id) {
        return transacciones.execute(estado -> usuarios.findById(id).orElseThrow().getCuenta().getVersion());
    }
}
