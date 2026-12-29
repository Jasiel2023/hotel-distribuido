package com.hotel.distribuido.usuario_servicio.dto;

import com.hotel.distribuido.usuario_servicio.model.EstadoCuenta;

public record CambiarEstadoCuentaRequest(EstadoCuenta estado, Long versionCuenta) {
}
