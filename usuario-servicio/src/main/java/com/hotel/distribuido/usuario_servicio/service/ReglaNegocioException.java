package com.hotel.distribuido.usuario_servicio.service;

import com.hotel.distribuido.usuario_servicio.dto.CodigoError;
import com.hotel.distribuido.usuario_servicio.dto.ErrorServicio;

public class ReglaNegocioException extends RuntimeException {
    private final ErrorServicio error;

    public ReglaNegocioException(CodigoError codigo, String mensaje) {
        super(mensaje);
        this.error = new ErrorServicio(codigo, mensaje);
    }

    public ErrorServicio getError() {
        return error;
    }
}
