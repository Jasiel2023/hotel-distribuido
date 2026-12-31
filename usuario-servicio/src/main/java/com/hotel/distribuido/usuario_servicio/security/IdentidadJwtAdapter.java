package com.hotel.distribuido.usuario_servicio.security;

import com.hotel.distribuido.usuario_servicio.service.IdentidadAutenticada;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Confia en el principal que Resource Server instala tras validar el JWT; no acepta IDs HTTP. */
@Component
public class IdentidadJwtAdapter {

    public IdentidadAutenticada actual() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken token) || !token.isAuthenticated()) {
            throw new AuthenticationCredentialsNotFoundException("Se requiere un JWT validado");
        }
        return new IdentidadAutenticada(UUID.fromString(token.getToken().getSubject()));
    }
}
