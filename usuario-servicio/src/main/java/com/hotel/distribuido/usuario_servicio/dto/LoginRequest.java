package com.hotel.distribuido.usuario_servicio.dto;

// No registrar ni serializar este DTO de entrada en respuestas.
public record LoginRequest(String correo, String clave) {

    @Override
    public String toString() {
        return "LoginRequest[correo=[OCULTO], clave=[OCULTA]]";
    }
}
