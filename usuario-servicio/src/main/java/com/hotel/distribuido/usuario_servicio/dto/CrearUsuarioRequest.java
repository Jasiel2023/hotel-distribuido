package com.hotel.distribuido.usuario_servicio.dto;

import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// No incluir la clave en toString ni registrar este DTO.
public record CrearUsuarioRequest(@NotBlank @Size(max = 100) String nombre,
                                  @NotBlank @Size(max = 100) String apellido,
                                  @Size(max = 30) String cedula,
                                  @NotBlank @Email @Size(max = 254) String correo,
                                  @NotBlank @Size(min = 12) String clave,
                                  @NotNull NombreRol rol) {

    @Override
    public String toString() {
        return "CrearUsuarioRequest[nombre=" + nombre + ", rol=" + rol + ", clave=[OCULTA]]";
    }
}
