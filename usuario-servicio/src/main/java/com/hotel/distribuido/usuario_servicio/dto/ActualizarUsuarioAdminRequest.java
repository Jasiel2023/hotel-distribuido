package com.hotel.distribuido.usuario_servicio.dto;

public record ActualizarUsuarioAdminRequest(String nombre, String apellido, String cedula, Long version) {
}
