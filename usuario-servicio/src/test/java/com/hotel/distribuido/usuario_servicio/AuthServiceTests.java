package com.hotel.distribuido.usuario_servicio;

import com.hotel.distribuido.usuario_servicio.dto.CodigoError;
import com.hotel.distribuido.usuario_servicio.dto.LoginRequest;
import com.hotel.distribuido.usuario_servicio.dto.LoginResponse;
import com.hotel.distribuido.usuario_servicio.model.Cuenta;
import com.hotel.distribuido.usuario_servicio.model.EstadoCuenta;
import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import com.hotel.distribuido.usuario_servicio.model.Usuario;
import com.hotel.distribuido.usuario_servicio.repository.RolRepository;
import com.hotel.distribuido.usuario_servicio.repository.UsuarioRepository;
import com.hotel.distribuido.usuario_servicio.service.AuthService;
import com.hotel.distribuido.usuario_servicio.service.ReglaNegocioException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@Transactional
@EnabledIfEnvironmentVariable(named = "USUARIO_TEST_DATABASE_URL", matches = "jdbc:postgresql:.*")
class AuthServiceTests {

    @DynamicPropertySource
    static void baseDeDatosDePrueba(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("USUARIO_TEST_DATABASE_URL"));
        properties.add("spring.datasource.username", () -> System.getenv("USUARIO_TEST_DATABASE_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("USUARIO_TEST_DATABASE_PASSWORD"));
    }

    @Autowired private AuthService auth;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private PasswordEncoder codificador;
    @Autowired private JwtEncoder jwtEncoder;
    @Autowired private EntityManager em;
    @Autowired private ObjectMapper json;

    private UUID usuarioId;
    private String correo;
    private String clave;
    private String hash;

    @BeforeEach
    void crearCuentaSoloEnTransaccionDePrueba() {
        correo = "login-" + UUID.randomUUID() + "@ejemplo.test";
        clave = UUID.randomUUID().toString();
        Usuario usuario = new Usuario("Ana", "Prueba", null,
                roles.findByNombre(NombreRol.CLIENTE).orElseThrow());
        Cuenta cuenta = new Cuenta(correo, codificador.encode(clave), usuario);
        usuarios.saveAndFlush(usuario);
        usuarioId = usuario.getId();
        hash = cuenta.getClaveHash();
        em.clear();
    }

    @Test
    void loginCorrectoEntregaContratoFrontendSinSecretos() {
        LoginResponse response = auth.login(new LoginRequest(correo, clave));
        assertEquals("Bearer", response.tokenType());
        assertEquals(900, response.expiresIn());
        assertEquals(usuarioId, response.usuario().id());
        assertEquals("Ana", response.usuario().nombre());
        assertEquals(List.of(NombreRol.CLIENTE), response.usuario().roles());
        assertNotNull(response.accessToken());
        String respuestaJson = json.writeValueAsString(response);
        assertTrue(respuestaJson.contains("\"accessToken\""));
        assertTrue(respuestaJson.contains("\"usuario\""));
        assertTrue(respuestaJson.contains("\"roles\":[\"CLIENTE\"]"));
        assertFalse(respuestaJson.contains(clave));
        assertFalse(respuestaJson.contains(hash));
        assertFalse(new LoginRequest(correo, clave).toString().contains(clave));
        assertFalse(response.toString().contains(response.accessToken()));
    }

    @Test
    void claveErroneaCorreoInexistenteYSuspensionCompartenErrorGenerico() {
        ReglaNegocioException incorrecta = error(new LoginRequest(correo, "clave-incorrecta"));
        ReglaNegocioException inexistente = error(new LoginRequest("no-" + correo, clave));
        ReglaNegocioException invalido = error(new LoginRequest("sin-correo", clave));
        ReglaNegocioException ausente = error(null);

        Cuenta cuenta = usuarios.findById(usuarioId).orElseThrow().getCuenta();
        cuenta.cambiarEstado(EstadoCuenta.SUSPENDIDA);
        em.flush();
        ReglaNegocioException suspendida = error(new LoginRequest(correo, clave));

        for (ReglaNegocioException fallo : List.of(incorrecta, inexistente, invalido, ausente, suspendida)) {
            assertEquals(CodigoError.NO_AUTORIZADO, fallo.getError().codigo());
            assertEquals("Credenciales invalidas", fallo.getError().mensaje());
            assertFalse(fallo.getMessage().contains(correo));
        }
    }

    @Test
    void normalizaCorreoYEmiteRolActualDesdePostgresql() {
        Usuario usuario = usuarios.findById(usuarioId).orElseThrow();
        usuario.cambiarRol(roles.findByNombre(NombreRol.RECEPCIONISTA).orElseThrow());
        em.flush();
        em.clear();

        LoginResponse response = auth.login(new LoginRequest("  " + correo.toUpperCase() + "  ", clave));
        assertEquals(List.of(NombreRol.RECEPCIONISTA), response.usuario().roles());
        assertEquals(List.of("RECEPCIONISTA"), gatewayDecoder("hotel-distribuido", "hotel-api")
                .decode(response.accessToken()).getClaimAsStringList("roles"));
    }

    @Test
    void respeta72BytesInclusoSiBcryptAceptariaElSufijo() {
        String limite = "p".repeat(72);
        Cuenta cuenta = usuarios.findById(usuarioId).orElseThrow().getCuenta();
        cuenta.actualizarClaveHash(codificador.encode(limite));
        em.flush();
        em.clear();

        assertEquals(usuarioId, auth.login(new LoginRequest(correo, limite)).usuario().id());
        assertEquals("Credenciales invalidas", error(new LoginRequest(correo, limite + "x"))
                .getError().mensaje());
        assertEquals("Credenciales invalidas", error(new LoginRequest(correo, "á".repeat(37)))
                .getError().mensaje());
    }

    @Test
    void gatewayVerificaHs256FirmaClaimsIssuerAudienciaYExpiracion() {
        LoginResponse response = auth.login(new LoginRequest(correo, clave));
        Jwt token = gatewayDecoder("hotel-distribuido", "hotel-api").decode(response.accessToken());
        assertEquals("HS256", token.getHeaders().get("alg"));
        assertEquals(usuarioId.toString(), token.getSubject());
        assertEquals(List.of("CLIENTE"), token.getClaimAsStringList("roles"));
        assertEquals("hotel-distribuido", token.getClaimAsString("iss"));
        assertEquals(List.of("hotel-api"), token.getAudience());
        assertEquals(900, token.getExpiresAt().getEpochSecond() - token.getIssuedAt().getEpochSecond());
        assertTrue(token.getExpiresAt().isAfter(Instant.now()));

        String[] piezas = response.accessToken().split("\\.");
        String firmaCorrupta = piezas[0] + "." + piezas[1] + "."
                + (piezas[2].charAt(0) == 'A' ? 'B' : 'A') + piezas[2].substring(1);
        assertThrows(JwtException.class, () -> gatewayDecoder("hotel-distribuido", "hotel-api")
                .decode(firmaCorrupta));
        assertThrows(JwtException.class, () -> gatewayDecoder("otro-emisor", "hotel-api")
                .decode(response.accessToken()));
        assertThrows(JwtException.class, () -> gatewayDecoder("hotel-distribuido", "otra-audiencia")
                .decode(response.accessToken()));

        JwtDecoder otraClave = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(
                "otra-clave-aleatoria-de-32-bytes-para-tests".getBytes(StandardCharsets.UTF_8), "HmacSHA256"))
                .build();
        assertThrows(JwtException.class, () -> otraClave.decode(response.accessToken()));
    }

    @Test
    void gatewayRechazaTokenExpiradoConFirmaCorrecta() {
        Instant ahora = Instant.now();
        String expirado = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().subject(usuarioId.toString()).claim("roles", List.of("CLIENTE"))
                        .issuer("hotel-distribuido").audience(List.of("hotel-api"))
                        .issuedAt(ahora.minusSeconds(1800)).expiresAt(ahora.minusSeconds(900))
                        .build())).getTokenValue();
        assertThrows(JwtException.class, () -> gatewayDecoder("hotel-distribuido", "hotel-api")
                .decode(expirado));
    }

    private ReglaNegocioException error(LoginRequest request) {
        return assertThrows(ReglaNegocioException.class, () -> auth.login(request));
    }

    // Replica las reglas del JwtDecoder de origin/api-gateway/auth, sin modificar ese modulo.
    private JwtDecoder gatewayDecoder(String issuer, String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(
                System.getenv("JWT_SECRET").getBytes(StandardCharsets.UTF_8), "HmacSHA256")).build();
        OAuth2TokenValidator<Jwt> issuerValidator = JwtValidators.createDefaultWithIssuer(issuer);
        OAuth2TokenValidator<Jwt> audienceValidator = jwt -> jwt.getAudience().contains(audience)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Audience invalida", null));
        decoder.setJwtValidator(jwt -> {
            OAuth2TokenValidatorResult result = issuerValidator.validate(jwt);
            return result.hasErrors() ? result : audienceValidator.validate(jwt);
        });
        return decoder;
    }
}
