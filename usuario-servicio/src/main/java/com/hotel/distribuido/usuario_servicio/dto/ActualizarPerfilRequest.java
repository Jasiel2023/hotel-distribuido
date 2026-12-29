package com.hotel.distribuido.usuario_servicio.dto;

public record ActualizarPerfilRequest(String nombre, String apellido, String cedula, Long version) {
}
