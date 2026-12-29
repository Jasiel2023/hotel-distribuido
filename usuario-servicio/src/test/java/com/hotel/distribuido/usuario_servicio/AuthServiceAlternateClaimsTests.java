package com.hotel.distribuido.usuario_servicio;

import com.hotel.distribuido.usuario_servicio.dto.LoginRequest;
import com.hotel.distribuido.usuario_servicio.model.Cuenta;
import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import com.hotel.distribuido.usuario_servicio.model.Usuario;
import com.hotel.distribuido.usuario_servicio.repository.RolRepository;
import com.hotel.distribuido.usuario_servicio.repository.UsuarioRepository;
import com.hotel.distribuido.usuario_servicio.service.AuthService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(properties = {
        "app.security.jwt.issuer=hotel-pruebas-alternativo",
        "app.security.jwt.audience=api-pruebas-alternativa"
})
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@Transactional
@EnabledIfEnvironmentVariable(named = "USUARIO_TEST_DATABASE_URL", matches = "jdbc:postgresql:.*")
class AuthServiceAlternateClaimsTests {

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
    @Autowired private JwtDecoder jwtDecoder;

    @Test
    void propiedadesAlternativasFirmanClaimsQueAceptaSoloElValidadorCorrespondiente() {
        String correo = "claims-" + UUID.randomUUID() + "@ejemplo.test";
        String clave = UUID.randomUUID().toString();
        Usuario usuario = new Usuario("Ana", "Prueba", null,
                roles.findByNombre(NombreRol.CLIENTE).orElseThrow());
        new Cuenta(correo, codificador.encode(clave), usuario);
        usuarios.saveAndFlush(usuario);

        String token = auth.login(new LoginRequest(correo, clave)).accessToken();
        assertEquals(usuario.getId().toString(), jwtDecoder.decode(token).getSubject());
        var aceptado = decoder("hotel-pruebas-alternativo", "api-pruebas-alternativa").decode(token);
        assertEquals(usuario.getId().toString(), aceptado.getSubject());
        assertEquals("hotel-pruebas-alternativo", aceptado.getClaimAsString("iss"));
        assertEquals(List.of("api-pruebas-alternativa"), aceptado.getAudience());
        assertThrows(JwtException.class, () -> decoder("hotel-distribuido", "api-pruebas-alternativa")
                .decode(token));
        assertThrows(JwtException.class, () -> decoder("hotel-pruebas-alternativo", "hotel-api")
                .decode(token));
    }

    private NimbusJwtDecoder decoder(String issuer, String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(
                System.getenv("JWT_SECRET").getBytes(StandardCharsets.UTF_8), "HmacSHA256")).build();
        var issuerValidator = JwtValidators.createDefaultWithIssuer(issuer);
        decoder.setJwtValidator(jwt -> {
            var result = issuerValidator.validate(jwt);
            if (result.hasErrors()) {
                return result;
            }
            return jwt.getAudience().contains(audience) ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Audience invalida", null));
        });
        return decoder;
    }
}
