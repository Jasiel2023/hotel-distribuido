package com.hotel.distribuido.usuario_servicio.service;

import com.hotel.distribuido.usuario_servicio.dto.LoginRequest;
import com.hotel.distribuido.usuario_servicio.dto.LoginResponse;
import com.hotel.distribuido.usuario_servicio.security.OrigenConfiable;
import org.springframework.stereotype.Service;

import java.util.Objects;

/** Unico punto de entrada permitido para un futuro adaptador HTTP de autenticacion. */
@Service
public class LoginLimitadoService {

    private final LoginRateLimiter limiter;
    private final AuthService auth;

    public LoginLimitadoService(LoginRateLimiter limiter, AuthService auth) {
        this.limiter = limiter;
        this.auth = auth;
    }

    public LoginResponse login(LoginRequest request, OrigenConfiable origen) {
        limiter.reservar(request, Objects.requireNonNull(origen, "El origen confiable es obligatorio"));
        return auth.login(request);
    }
}
