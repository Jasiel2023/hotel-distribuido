package com.hotel.distribuido.usuario_servicio.dto;

import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record CambiarRolRequest(@NotNull NombreRol rol, @NotNull @PositiveOrZero Long version) {
}
