package com.hotel.distribuido.usuario_servicio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.junit.jupiter.api.Assertions.assertThrows;

class TestDatabaseGuardTests {

    @Test
    void rechazaConfiguracionIncompletaSinAbrirConexion() {
        assertThrows(IllegalStateException.class,
                () -> TestDatabaseGuard.verify("jdbc:postgresql://127.0.0.1/test", "usuario", "clave", null));
        assertThrows(IllegalStateException.class,
                () -> TestDatabaseGuard.verify("jdbc:h2:mem:test", "usuario", "clave", "test"));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "USUARIO_TEST_DATABASE_URL", matches = "jdbc:postgresql:.*")
    void rechazaMarcadorIncorrectoMedianteConexionSoloLectura() {
        assertThrows(IllegalStateException.class,
                () -> TestDatabaseGuard.verify(System.getenv("USUARIO_TEST_DATABASE_URL"),
                        System.getenv("USUARIO_TEST_DATABASE_USERNAME"),
                        System.getenv("USUARIO_TEST_DATABASE_PASSWORD"),
                        "base-no-autorizada"));
    }
}
