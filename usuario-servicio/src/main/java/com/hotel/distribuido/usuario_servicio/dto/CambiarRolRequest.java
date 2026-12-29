package com.hotel.distribuido.usuario_servicio.dto;

import com.hotel.distribuido.usuario_servicio.model.NombreRol;

public record CambiarRolRequest(NombreRol rol, Long version) {
}
