package com.hotel.distribuido.usuario_servicio.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record ActualizarUsuarioAdminRequest(@NotBlank @Size(max = 100) String nombre,
                                            @NotBlank @Size(max = 100) String apellido,
                                            @Size(max = 30) String cedula,
                                            @NotNull @PositiveOrZero Long version) {
}
