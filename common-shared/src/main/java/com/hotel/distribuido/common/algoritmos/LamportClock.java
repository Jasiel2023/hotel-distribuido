package com.hotel.distribuido.common.algoritmos;

/**
 * Reloj logico de Lamport para ordenar eventos en un proceso distribuido.
 *
 * Esta clase solo mantiene la marca logica local. La comunicacion de mensajes
 * y la persistencia del valor quedan a cargo del servicio que la utilice.
 */
public final class LamportClock {

    private long value;

    /**
     * Crea un reloj iniciado en cero.
     */
    public LamportClock() {
        this(0);
    }

    /**
     * Crea un reloj con una marca inicial.
     *
     * @param initialValue marca inicial no negativa
     */
    public LamportClock(long initialValue) {
        if (initialValue < 0) {
            throw new IllegalArgumentException("La marca inicial no puede ser negativa");
        }
        value = initialValue;
    }

    /**
     * Avanza el reloj para un evento local o para enviar un mensaje.
     *
     * @return la nueva marca del evento
     */
    public synchronized long tick() {
        return ++value;
    }

    /**
     * Actualiza el reloj al recibir un mensaje de otro proceso.
     *
     * @param receivedValue marca recibida
     * @return la nueva marca del evento de recepcion
     */
    public synchronized long receive(long receivedValue) {
        if (receivedValue < 0) {
            throw new IllegalArgumentException("La marca recibida no puede ser negativa");
        }
        value = Math.max(value, receivedValue) + 1;
        return value;
    }

    /**
     * Obtiene la marca actual sin avanzar el reloj.
     *
     * @return marca logica actual
     */
    public synchronized long currentValue() {
        return value;
    }
}
