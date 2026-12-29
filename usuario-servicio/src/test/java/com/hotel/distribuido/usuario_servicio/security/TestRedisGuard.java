package com.hotel.distribuido.usuario_servicio.security;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

import java.time.Duration;

/** Impide ejecutar pruebas de cuota contra un Redis que no tenga la marca de pruebas. */
public final class TestRedisGuard implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        String host = System.getenv("USUARIO_TEST_REDIS_HOST");
        String port = System.getenv("USUARIO_TEST_REDIS_PORT");
        String id = System.getenv("USUARIO_TEST_REDIS_ID");
        if (!"127.0.0.1".equals(host) || port == null || id == null || id.isBlank()) {
            throw new IllegalStateException("Se requiere Redis aislado identificado en loopback");
        }
        int numero;
        try {
            numero = Integer.parseInt(port);
            if (numero < 1 || numero > 65535) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Puerto Redis de pruebas invalido", e);
        }
        RedisClient cliente = RedisClient.create(RedisURI.builder().withHost(host).withPort(numero)
                .withTimeout(Duration.ofMillis(500)).build());
        try (var conexion = cliente.connect()) {
            if (!id.equals(conexion.sync().get("hotel:usuario:test:identity"))) {
                throw new IllegalStateException("La identidad de Redis no coincide con el entorno de pruebas");
            }
        } finally {
            cliente.shutdown();
        }
    }
}
