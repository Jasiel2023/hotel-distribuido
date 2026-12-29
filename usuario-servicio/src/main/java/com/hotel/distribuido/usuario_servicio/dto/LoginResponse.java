package com.hotel.distribuido.usuario_servicio.dto;

import com.hotel.distribuido.usuario_servicio.model.NombreRol;

import java.util.List;
import java.util.UUID;

public record LoginResponse(String accessToken, String tokenType, long expiresIn, UsuarioLogin usuario) {

    @Override
    public String toString() {
        return "LoginResponse[accessToken=[OCULTO], tokenType=" + tokenType
                + ", expiresIn=" + expiresIn + ", usuario=" + usuario + "]";
    }

    public record UsuarioLogin(UUID id, String nombre, List<NombreRol> roles) {
        public UsuarioLogin {
            roles = List.copyOf(roles);
        }
    }
}
