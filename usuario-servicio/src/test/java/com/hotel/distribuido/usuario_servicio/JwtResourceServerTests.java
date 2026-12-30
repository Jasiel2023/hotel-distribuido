package com.hotel.distribuido.usuario_servicio;

import com.hotel.distribuido.usuario_servicio.dto.CambiarEstadoCuentaRequest;
import com.hotel.distribuido.usuario_servicio.dto.CambiarRolRequest;
import com.hotel.distribuido.usuario_servicio.dto.LoginRequest;
import com.hotel.distribuido.usuario_servicio.model.Cuenta;
import com.hotel.distribuido.usuario_servicio.model.EstadoCuenta;
import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import com.hotel.distribuido.usuario_servicio.model.Usuario;
import com.hotel.distribuido.usuario_servicio.repository.RolRepository;
import com.hotel.distribuido.usuario_servicio.repository.UsuarioRepository;
import com.hotel.distribuido.usuario_servicio.security.IdentidadJwtAdapter;
import com.hotel.distribuido.usuario_servicio.service.AuthService;
import com.hotel.distribuido.usuario_servicio.service.IdentidadAutenticada;
import com.hotel.distribuido.usuario_servicio.service.ReglaNegocioException;
import com.hotel.distribuido.usuario_servicio.service.UsuarioService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@Import(JwtResourceServerTests.EndpointsSoloDePrueba.class)
@EnabledIfEnvironmentVariable(named = "USUARIO_TEST_DATABASE_URL", matches = "jdbc:postgresql:.*")
class JwtResourceServerTests {

    private static final String ACTOR = "/api/usuarios/_seguridad-pruebas/actor";
    private static final String PERFIL = "/api/usuarios/_seguridad-pruebas/perfil";
    private static final String ADMIN = "/api/usuarios/_seguridad-pruebas/admin";

    @DynamicPropertySource
    static void baseDeDatosDePrueba(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("USUARIO_TEST_DATABASE_URL"));
        properties.add("spring.datasource.username", () -> System.getenv("USUARIO_TEST_DATABASE_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("USUARIO_TEST_DATABASE_PASSWORD"));
    }

    @Autowired private MockMvc mvc;
    @Autowired private AuthService auth;
    @Autowired private JwtEncoder encoder;
    @Autowired private UsuarioService servicio;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private PasswordEncoder codificador;
    @Autowired private TransactionTemplate transacciones;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private IdentidadJwtAdapter identidad;

    private final List<UUID[]> datosDePrueba = new ArrayList<>();
    private UUID actorAdmin;
    private UUID titular;
    private String correoTitular;
    private String claveTitular;

    @BeforeEach
    void crearSoloDosAdministradoresDePrueba() {
        actorAdmin = crearAdministrador("actor-seguridad-" + UUID.randomUUID() + "@ejemplo.test",
                UUID.randomUUID().toString());
        correoTitular = "titular-seguridad-" + UUID.randomUUID() + "@ejemplo.test";
        claveTitular = UUID.randomUUID().toString();
        titular = crearAdministrador(correoTitular, claveTitular);
    }

    @AfterEach
    void eliminarSoloLosActoresDeEstaPrueba() {
        transacciones.executeWithoutResult(estado -> {
            for (UUID[] ids : datosDePrueba) {
                assertEquals(1, jdbc.update("DELETE FROM cuentas WHERE id = ?", ids[1]));
                assertEquals(1, jdbc.update("DELETE FROM usuarios WHERE id = ?", ids[0]));
            }
        });
    }

    @Test
    void tokenEmitidoAutenticaPrincipalRealSinConfiarEnCabeceras() throws Exception {
        assertThrows(org.springframework.security.authentication.AuthenticationCredentialsNotFoundException.class,
                identidad::actual);
        String jwt = tokenEmitido();
        mvc.perform(get(ACTOR).header("Authorization", "Bearer " + jwt)
                        .header("X-User-Id", actorAdmin.toString()).header("X-Role", "CLIENTE"))
                .andExpect(status().isOk())
                .andExpect(content().string(titular.toString()))
                .andExpect(result -> assertNull(result.getRequest().getSession(false)));
    }

    @Test
    void sinTokenOCabecerasFalsificadasNoAutentican() throws Exception {
        mvc.perform(get(ACTOR)).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.path").value(ACTOR))
                .andExpect(result -> assertFalse(result.getResponse().getContentAsString().contains(claveTitular)));
        mvc.perform(get(ACTOR).header("X-User-Id", titular.toString())
                        .header("X-Role", "ADMINISTRADOR"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginSinCredencialesYRutasFueraDelAreaPreparadaNoSeExponen() throws Exception {
        String jwt = tokenEmitido();
        mvc.perform(post("/api/auth/login").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/no-autorizado").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("FORBIDDEN"));
        mvc.perform(get("/api/usuarios/no-existe/ruta").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isNotFound());
    }

    @Test
    void rechazaFirmaModificadaYOtrosAlgoritmos() throws Exception {
        String jwt = tokenEmitido();
        String[] partes = jwt.split("\\.");
        String firmaCorrupta = partes[0] + "." + partes[1] + "."
                + (partes[2].charAt(0) == 'A' ? 'B' : 'A') + partes[2].substring(1);
        assertTokenRechazado(firmaCorrupta);
        String cabeceraAjena = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS512\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        assertTokenRechazado(cabeceraAjena + "." + partes[1] + "." + partes[2]);
        String sinFirma = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        assertTokenRechazado(sinFirma + "." + partes[1] + ".");
    }

    @Test
    void rechazaTiempoIssuerYAudienciaInvalidos() throws Exception {
        Instant ahora = Instant.now();
        assertTokenRechazado(firmar(titular.toString(), List.of("ADMINISTRADOR"),
                ahora.minusSeconds(1200), ahora.minusSeconds(120), "hotel-distribuido", List.of("hotel-api")));
        assertTokenRechazado(firmar(titular.toString(), List.of("ADMINISTRADOR"),
                ahora.plusSeconds(3600), ahora.plusSeconds(4000), "hotel-distribuido", List.of("hotel-api")));
        assertTokenRechazado(firmar(titular.toString(), List.of("ADMINISTRADOR"),
                null, ahora.plusSeconds(900), "hotel-distribuido", List.of("hotel-api")));
        assertTokenRechazado(firmar(titular.toString(), List.of("ADMINISTRADOR"),
                ahora, null, "hotel-distribuido", List.of("hotel-api")));
        assertTokenRechazado(firmar(titular.toString(), List.of("ADMINISTRADOR"),
                ahora, ahora.plusSeconds(900), "otro-emisor", List.of("hotel-api")));
        assertTokenRechazado(firmar(titular.toString(), List.of("ADMINISTRADOR"),
                ahora, ahora.plusSeconds(900), "hotel-distribuido", List.of("otra-api")));
    }

    @Test
    void rechazaSubYRolesAusentesOInvalidosAunqueLaFirmaSeaCorrecta() throws Exception {
        Instant ahora = Instant.now();
        assertTokenRechazado(firmar(null, List.of("ADMINISTRADOR"), ahora, ahora.plusSeconds(900),
                "hotel-distribuido", List.of("hotel-api")));
        assertTokenRechazado(firmar("no-es-uuid", List.of("ADMINISTRADOR"), ahora, ahora.plusSeconds(900),
                "hotel-distribuido", List.of("hotel-api")));
        for (Object roles : List.of(List.of(), List.of("GERENTE"), List.of("ROLE_ADMINISTRADOR"),
                List.of(42), List.of("CLIENTE", "CLIENTE"))) {
            assertTokenRechazado(firmar(titular.toString(), roles, ahora, ahora.plusSeconds(900),
                    "hotel-distribuido", List.of("hotel-api")));
        }
        assertTokenRechazado(firmar(titular.toString(), null, ahora, ahora.plusSeconds(900),
                "hotel-distribuido", List.of("hotel-api")));
    }

    @Test
    void permisosRevocadosSeCompruebanEnBaseAunqueElJwtSigaVigente() throws Exception {
        String jwt = tokenEmitido();
        String authorization = "Bearer " + jwt;
        mvc.perform(get(PERFIL).header("Authorization", authorization)).andExpect(status().isOk());
        mvc.perform(get(ADMIN).header("Authorization", authorization)).andExpect(status().isOk());

        IdentidadAutenticada admin = new IdentidadAutenticada(actorAdmin);
        var estadoActual = servicio.consultarPorId(admin, titular);
        servicio.cambiarRol(admin, titular, new CambiarRolRequest(NombreRol.CLIENTE, estadoActual.version()));
        mvc.perform(get(ACTOR).header("Authorization", authorization)).andExpect(status().isOk());
        mvc.perform(get(ADMIN).header("Authorization", authorization)).andExpect(status().isForbidden());

        estadoActual = servicio.consultarPorId(admin, titular);
        servicio.cambiarEstado(admin, titular,
                new CambiarEstadoCuentaRequest(EstadoCuenta.SUSPENDIDA, estadoActual.versionCuenta()));
        mvc.perform(get(PERFIL).header("Authorization", authorization)).andExpect(status().isForbidden());
    }

    private void assertTokenRechazado(String token) throws Exception {
        mvc.perform(get(ACTOR).header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(result -> {
                    String body = result.getResponse().getContentAsString();
                    assertFalse(body.contains(token));
                    assertFalse(body.contains("JWT_SECRET"));
                });
    }

    private String tokenEmitido() {
        return auth.login(new LoginRequest(correoTitular, claveTitular)).accessToken();
    }

    private String firmar(String subject, Object roles, Instant iat, Instant exp,
                          String issuer, List<String> audience) {
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder();
        if (subject != null) claims.subject(subject);
        if (roles != null) claims.claim("roles", roles);
        if (iat != null) claims.issuedAt(iat);
        if (exp != null) claims.expiresAt(exp);
        if (issuer != null) claims.issuer(issuer);
        if (audience != null) claims.audience(audience);
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                claims.build())).getTokenValue();
    }

    private UUID crearAdministrador(String correo, String clave) {
        UUID[] ids = transacciones.execute(estado -> {
            Usuario usuario = new Usuario("Admin", "Temporal", null,
                    roles.findByNombre(NombreRol.ADMINISTRADOR).orElseThrow());
            Cuenta cuenta = new Cuenta(correo, codificador.encode(clave), usuario);
            usuarios.saveAndFlush(usuario);
            return new UUID[]{usuario.getId(), cuenta.getId()};
        });
        datosDePrueba.add(ids);
        return ids[0];
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class EndpointsSoloDePrueba {
        @Bean
        EndpointDePrueba endpointDePrueba(IdentidadJwtAdapter identidad, UsuarioService servicio) {
            return new EndpointDePrueba(identidad, servicio);
        }
    }

    @RestController
    static class EndpointDePrueba {
        private final IdentidadJwtAdapter identidad;
        private final UsuarioService servicio;

        EndpointDePrueba(IdentidadJwtAdapter identidad, UsuarioService servicio) {
            this.identidad = identidad;
            this.servicio = servicio;
        }

        @GetMapping(ACTOR)
        String actor() {
            return identidad.actual().usuarioId().toString();
        }

        @GetMapping(PERFIL)
        String perfil() {
            IdentidadAutenticada actor = identidad.actual();
            return servicio.consultarPorId(actor, actor.usuarioId()).nombre();
        }

        @GetMapping(ADMIN)
        String administrador() {
            return servicio.consultarRoles(identidad.actual()).toString();
        }

        @ExceptionHandler(ReglaNegocioException.class)
        ResponseEntity<String> denegado(ReglaNegocioException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Acceso denegado");
        }
    }
}
