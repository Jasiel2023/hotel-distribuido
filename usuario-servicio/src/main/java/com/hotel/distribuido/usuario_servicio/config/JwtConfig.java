package com.hotel.distribuido.usuario_servicio.config;

import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Configuration(proxyBeanMethods = false)
public class JwtConfig {

    @Bean
    JwtEncoder jwtEncoder(@Value("${app.security.jwt.secret}") String secret) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(secretBytes(secret)));
    }

    @Bean
    JwtDecoder jwtDecoder(@Value("${app.security.jwt.secret}") String secret,
                          @Value("${app.security.jwt.issuer}") String issuer,
                          @Value("${app.security.jwt.audience}") String audience) {
        if (issuer == null || issuer.isBlank() || audience == null || audience.isBlank()) {
            throw new IllegalStateException("JWT_ISSUER y JWT_AUDIENCE son obligatorios");
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(
                new SecretKeySpec(secretBytes(secret), "HmacSHA256"))
                .macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> standard = JwtValidators.createDefaultWithIssuer(issuer);
        decoder.setJwtValidator(jwt -> {
            OAuth2TokenValidatorResult result = standard.validate(jwt);
            return result.hasErrors() ? result : validarClaims(jwt, audience);
        });
        return decoder;
    }

    private byte[] secretBytes(String secret) {
        if (secret == null || secret.isBlank() || "${JWT_SECRET}".equals(secret)) {
            throw new IllegalStateException("JWT_SECRET es obligatorio y debe configurarse externamente");
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET debe contener al menos 32 bytes UTF-8 aleatorios");
        }
        return bytes;
    }

    private OAuth2TokenValidatorResult validarClaims(Jwt jwt, String audience) {
        Object subject = jwt.getClaims().get("sub");
        Object roles = jwt.getClaims().get("roles");
        Object issuedAt = jwt.getClaims().get("iat");
        Object expiresAt = jwt.getClaims().get("exp");
        if (!(subject instanceof String sub) || !esUuidCanonico(sub)
                || !(roles instanceof List<?> lista) || !rolesValidos(lista)
                || !(issuedAt instanceof Instant iat) || !(expiresAt instanceof Instant exp)
                || !(jwt.getClaims().get("aud") instanceof List<?> audiencias)
                || !audiencias.contains(audience) || !exp.isAfter(iat)
                || iat.isAfter(Instant.now().plusSeconds(60)) || !exp.isAfter(Instant.now())) {
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Claims JWT invalidos", null));
        }
        return OAuth2TokenValidatorResult.success();
    }

    private boolean esUuidCanonico(String sub) {
        try {
            return UUID.fromString(sub).toString().equals(sub);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private boolean rolesValidos(List<?> roles) {
        if (roles.isEmpty()) {
            return false;
        }
        Set<String> nombres = new HashSet<>();
        for (Object valor : roles) {
            if (!(valor instanceof String nombre) || !nombres.add(nombre)) {
                return false;
            }
            try {
                NombreRol.valueOf(nombre);
            } catch (IllegalArgumentException e) {
                return false;
            }
        }
        return true;
    }
}
