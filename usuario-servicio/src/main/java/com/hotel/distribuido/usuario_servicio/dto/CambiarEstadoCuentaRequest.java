package com.hotel.distribuido.usuario_servicio.dto;

import com.hotel.distribuido.usuario_servicio.model.EstadoCuenta;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record CambiarEstadoCuentaRequest(@NotNull EstadoCuenta estado,
                                        @NotNull @PositiveOrZero Long versionCuenta) {
}
