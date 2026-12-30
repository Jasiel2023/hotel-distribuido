package com.hotel.distribuido.usuario_servicio.dto;

import com.hotel.distribuido.usuario_servicio.model.EstadoCuenta;
import com.hotel.distribuido.usuario_servicio.model.NombreRol;

import java.time.Instant;
import java.util.UUID;

public record UsuarioResponse(UUID id, String nombre, String apellido, String cedula, String correo,
                              NombreRol rol, EstadoCuenta estado, Instant creadoEn, Instant actualizadoEn,
                              Long version, Long versionCuenta) {
}
