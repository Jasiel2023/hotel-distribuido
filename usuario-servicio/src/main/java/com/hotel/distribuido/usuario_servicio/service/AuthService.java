package com.hotel.distribuido.usuario_servicio.service;

import com.hotel.distribuido.usuario_servicio.config.PasswordConfig;
import com.hotel.distribuido.usuario_servicio.dto.CodigoError;
import com.hotel.distribuido.usuario_servicio.dto.LoginRequest;
import com.hotel.distribuido.usuario_servicio.dto.LoginResponse;
import com.hotel.distribuido.usuario_servicio.model.Cuenta;
import com.hotel.distribuido.usuario_servicio.model.EstadoCuenta;
import com.hotel.distribuido.usuario_servicio.model.Usuario;
import com.hotel.distribuido.usuario_servicio.repository.CuentaRepository;
import com.hotel.distribuido.usuario_servicio.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {

    public static final long EXPIRES_IN_SECONDS = 900;
    private static final String ERROR_CREDENCIALES = "Credenciales invalidas";

    private final CuentaRepository cuentas;
    private final UsuarioRepository usuarios;
    private final EntityManager entityManager;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final String issuer;
    private final String audience;
    private final String dummyHash;

    public AuthService(CuentaRepository cuentas, UsuarioRepository usuarios, EntityManager entityManager,
                       PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder,
                       @Value("${app.security.jwt.issuer}") String issuer,
                       @Value("${app.security.jwt.audience}") String audience) {
        if (issuer == null || issuer.isBlank() || audience == null || audience.isBlank()) {
            throw new IllegalStateException("JWT_ISSUER y JWT_AUDIENCE son obligatorios");
        }
        this.cuentas = cuentas;
        this.usuarios = usuarios;
        this.entityManager = entityManager;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.issuer = issuer;
        this.audience = audience;
        // El correo inexistente pasa por el mismo trabajo BCrypt que uno existente.
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        String correo = null;
        if (request != null) {
            try {
                correo = Cuenta.normalizarCorreo(request.correo());
            } catch (IllegalArgumentException ignored) {
                // Responder igual que para correo inexistente, sin revelar detalles.
            }
        }
        CuentaRepository.CredencialesLogin credenciales = correo == null ? null
                : cuentas.buscarCredencialesPorCorreo(correo).orElse(null);
        String clave = request == null || request.clave() == null ? "" : request.clave();
        boolean longitudValida = clave.getBytes(StandardCharsets.UTF_8).length <= PasswordConfig.BCRYPT_MAX_BYTES;
        String hashComprobado = credenciales == null || !longitudValida ? dummyHash : credenciales.getClaveHash();
        boolean coincide = passwordEncoder.matches(longitudValida ? clave : "", hashComprobado);
        if (credenciales == null || !longitudValida || !coincide) {
            throw credencialesInvalidas();
        }

        // BCrypt se hizo sin locks. Tras verificarlo se sigue el mismo orden que las
        // escrituras del servicio: Usuario -> Cuenta (sin bloqueo global de rol).
        UUID usuarioId = credenciales.getUsuarioId();
        Usuario usuario = usuarios.bloquearPorId(usuarioId).orElseThrow(this::credencialesInvalidas);
        Cuenta cuentaBloqueada = cuentas.bloquearPorUsuarioId(usuarioId).orElseThrow(this::credencialesInvalidas);
        // No depender del estado de entidades ya gestionadas por un contexto JPA mayor.
        entityManager.refresh(usuario);
        entityManager.refresh(cuentaBloqueada);
        if (!credenciales.getCuentaId().equals(cuentaBloqueada.getId())
                || !hashComprobado.equals(cuentaBloqueada.getClaveHash())
                || cuentaBloqueada.getEstado() != EstadoCuenta.ACTIVA) {
            throw credencialesInvalidas();
        }

        String rol = usuario.getRol().getNombre().name();
        Instant emitido = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(usuario.getId().toString())
                .claim("roles", List.of(rol))
                .issuer(issuer)
                .audience(List.of(audience))
                .issuedAt(emitido)
                .expiresAt(emitido.plusSeconds(EXPIRES_IN_SECONDS))
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new LoginResponse(token, "Bearer", EXPIRES_IN_SECONDS,
                new LoginResponse.UsuarioLogin(usuario.getId(), usuario.getNombre(),
                        List.of(usuario.getRol().getNombre())));
    }

    private ReglaNegocioException credencialesInvalidas() {
        return new ReglaNegocioException(CodigoError.NO_AUTORIZADO, ERROR_CREDENCIALES);
    }
}
