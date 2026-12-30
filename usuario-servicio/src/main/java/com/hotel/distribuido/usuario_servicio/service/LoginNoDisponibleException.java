package com.hotel.distribuido.usuario_servicio.service;

public class LoginNoDisponibleException extends RuntimeException {
    public LoginNoDisponibleException() {
        super("Autenticacion temporalmente no disponible");
    }
}
