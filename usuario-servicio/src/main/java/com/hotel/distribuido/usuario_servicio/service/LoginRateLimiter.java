package com.hotel.distribuido.usuario_servicio.service;

import com.hotel.distribuido.usuario_servicio.config.LoginRateLimitConfig.Propiedades;
import com.hotel.distribuido.usuario_servicio.dto.LoginRequest;
import com.hotel.distribuido.usuario_servicio.model.Cuenta;
import com.hotel.distribuido.usuario_servicio.security.OrigenConfiable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

@Component
public class LoginRateLimiter {

    private final StringRedisTemplate redis;
    private final DefaultRedisScript<List> script;
    private final Propiedades limites;
    private final SecretKeySpec clave;

    public LoginRateLimiter(StringRedisTemplate redis, DefaultRedisScript<List> script, Propiedades limites,
                            @Value("${app.security.jwt.secret}") String jwtSecret) {
        this.redis = redis;
        this.script = script;
        this.limites = limites;
        String hmacSecret = limites.hmacSecret();
        if (hmacSecret == null || hmacSecret.getBytes(StandardCharsets.UTF_8).length < 32
                || hmacSecret.equals(jwtSecret) || "${LOGIN_RATE_LIMIT_HMAC_SECRET}".equals(hmacSecret)) {
            throw new IllegalStateException("Se requiere un secreto HMAC externo distinto del secreto JWT");
        }
        this.clave = new SecretKeySpec(hmacSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    public void reservar(LoginRequest request, OrigenConfiable origen) {
        Objects.requireNonNull(origen, "El origen confiable es obligatorio");
        byte[] ip = origen.direccion();
        String correo;
        try {
            String entrada = request == null ? null : request.correo();
            correo = entrada == null || entrada.length() > 512 ? "!invalido" : Cuenta.normalizarCorreo(entrada);
        } catch (IllegalArgumentException e) {
            correo = "!invalido";
        }
        // Separacion de dominios: nunca incluir datos personales en claves o mensajes.
        String origenOpaco = hmac("origen", ip);
        String parOpaco = hmac("par", (correo + ":" + origenOpaco).getBytes(StandardCharsets.UTF_8));
        List<?> resultado;
        try {
            resultado = redis.execute(script, List.of("rl:v1:{login}:par:" + parOpaco,
                            "rl:v1:{login}:origen:" + origenOpaco),
                    Integer.toString(limites.pairCapacity()), Long.toString(limites.pairRefill().toMillis()),
                    Integer.toString(limites.originCapacity()), Long.toString(limites.originRefill().toMillis()));
        } catch (DataAccessException e) {
            // No reintentar: un timeout puede ocurrir despues de que Redis haya consumido los tokens.
            throw new LoginNoDisponibleException();
        }
        if (resultado == null || resultado.size() != 2
                || !(resultado.get(0) instanceof Number permitido)
                || !(resultado.get(1) instanceof Number espera)) {
            throw new LoginNoDisponibleException();
        }
        if (permitido.longValue() == 0) {
            throw new CuotaLoginAgotadaException(espera.longValue());
        }
        if (permitido.longValue() != 1 || espera.longValue() != 0) {
            throw new LoginNoDisponibleException();
        }
    }

    private String hmac(String dominio, byte[] dato) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(clave);
            mac.update(dominio.getBytes(StandardCharsets.UTF_8));
            mac.update((byte) 0);
            return HexFormat.of().formatHex(mac.doFinal(dato));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo calcular el identificador opaco", e);
        }
    }
}
