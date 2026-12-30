package com.hotel.distribuido.usuario_servicio.security;

import java.net.InetAddress;
import java.util.Objects;

/** Solo un futuro adaptador dentro de este paquete puede acreditar el origen de red. */
public final class OrigenConfiable {

    private final byte[] direccion;

    private OrigenConfiable(byte[] direccion) {
        this.direccion = direccion;
    }

    // No construir a partir de cabeceras HTTP sin verificar; no existe origen por defecto.
    static OrigenConfiable desdeAdaptador(InetAddress direccion) {
        return new OrigenConfiable(Objects.requireNonNull(direccion, "Se requiere origen confiable").getAddress());
    }

    public byte[] direccion() {
        return direccion.clone();
    }

    @Override
    public String toString() {
        return "OrigenConfiable[OCULTO]";
    }
}
