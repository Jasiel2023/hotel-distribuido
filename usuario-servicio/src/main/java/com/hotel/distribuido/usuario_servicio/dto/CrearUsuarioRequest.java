package com.hotel.distribuido.usuario_servicio.dto;

import com.hotel.distribuido.usuario_servicio.model.NombreRol;

// No incluir la clave en toString ni registrar este DTO.
public record CrearUsuarioRequest(String nombre, String apellido, String cedula, String correo,
                                  String clave, NombreRol rol) {

    @Override
    public String toString() {
        return "CrearUsuarioRequest[nombre=" + nombre + ", rol=" + rol + ", clave=[OCULTA]]";
    }
}
