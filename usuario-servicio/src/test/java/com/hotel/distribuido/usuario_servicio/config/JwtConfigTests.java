package com.hotel.distribuido.usuario_servicio.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtConfigTests {

    @Test
    void noIniciaConClaveVaciaYExplicaLaCausa() {
        new ApplicationContextRunner().withUserConfiguration(JwtConfig.class)
                .withPropertyValues("app.security.jwt.secret=")
                .run(context -> {
                    Throwable causa = context.getStartupFailure();
                    assertNotNull(causa);
                    while (causa.getCause() != null) {
                        causa = causa.getCause();
                    }
                    assertTrue(causa instanceof IllegalStateException);
                    assertTrue(causa.getMessage().contains("JWT_SECRET es obligatorio"));
                });
    }

    @Test
    void noIniciaSiFaltaJwtSecretAunqueElProcesoDePruebasLoTenga() {
        new ApplicationContextRunner().withUserConfiguration(JwtConfig.class)
                .withInitializer(context -> {
                    context.getEnvironment().getPropertySources()
                            .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                    context.getEnvironment().getPropertySources()
                            .remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
                })
                .withPropertyValues("app.security.jwt.secret=${JWT_SECRET}")
                .run(context -> {
                    Throwable causa = context.getStartupFailure();
                    assertNotNull(causa);
                    while (causa.getCause() != null) {
                        causa = causa.getCause();
                    }
                    assertTrue(causa instanceof IllegalStateException);
                    assertTrue(causa.getMessage().contains("JWT_SECRET"));
                    assertTrue(causa.getMessage().contains("es obligatorio"));
                });
    }

    @Test
    void rechazaClaveAusenteOVacia() {
        JwtConfig configuracion = new JwtConfig();
        assertThrows(IllegalStateException.class, () -> configuracion.jwtEncoder(null));
        assertThrows(IllegalStateException.class, () -> configuracion.jwtEncoder("  "));
    }

    @Test
    void rechazaClaveMenorDe32Bytes() {
        JwtConfig configuracion = new JwtConfig();
        assertThrows(IllegalStateException.class, () -> configuracion.jwtEncoder("demasiado-corta"));
        assertThrows(IllegalStateException.class, () -> configuracion.jwtEncoder("á".repeat(15)));
    }

    @Test
    void decodificadorTambienFallaSinClaveOConClaveDebil() {
        JwtConfig configuracion = new JwtConfig();
        assertThrows(IllegalStateException.class,
                () -> configuracion.jwtDecoder(null, "hotel-distribuido", "hotel-api"));
        assertThrows(IllegalStateException.class,
                () -> configuracion.jwtDecoder("clave-corta", "hotel-distribuido", "hotel-api"));
    }

    @Test
    void decodificadorRequiereEmisorYAudiencia() {
        JwtConfig configuracion = new JwtConfig();
        String secretoLocalSoloParaPrueba = "suficientes-caracteres-para-la-prueba-de-configuracion";
        assertThrows(IllegalStateException.class,
                () -> configuracion.jwtDecoder(secretoLocalSoloParaPrueba, "", "hotel-api"));
        assertThrows(IllegalStateException.class,
                () -> configuracion.jwtDecoder(secretoLocalSoloParaPrueba, "hotel-distribuido", ""));
    }
}
