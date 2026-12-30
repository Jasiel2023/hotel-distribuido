package com.hotel.distribuido.usuario_servicio.service;

public class CuotaLoginAgotadaException extends RuntimeException {
    private final long retryAfterMillis;

    public CuotaLoginAgotadaException(long retryAfterMillis) {
        super("Presupuesto de autenticacion agotado");
        this.retryAfterMillis = retryAfterMillis;
    }

    public long retryAfterMillis() {
        return retryAfterMillis;
    }
}
