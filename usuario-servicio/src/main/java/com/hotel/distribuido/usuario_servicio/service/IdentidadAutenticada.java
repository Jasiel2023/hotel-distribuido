package com.hotel.distribuido.usuario_servicio.service;

import java.util.Objects;
import java.util.UUID;

/**
 * Contrato de confianza: este objeto NO autentica ni prueba criptograficamente su usuarioId.
 * Un futuro adaptador debe construirlo exclusivamente desde un principal JWT validado,
 * nunca desde un parametro, cabecera no verificada o DTO del cliente.
 */
public record IdentidadAutenticada(UUID usuarioId) {
    public IdentidadAutenticada {
        Objects.requireNonNull(usuarioId, "usuarioId");
    }
}
