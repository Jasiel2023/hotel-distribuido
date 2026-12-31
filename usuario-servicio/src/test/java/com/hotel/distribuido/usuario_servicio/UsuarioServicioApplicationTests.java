package com.hotel.distribuido.usuario_servicio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ContextConfiguration;

@SpringBootTest
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@EnabledIfEnvironmentVariable(named = "USUARIO_TEST_DATABASE_URL", matches = "jdbc:postgresql:.*")
class UsuarioServicioApplicationTests {

	@DynamicPropertySource
	static void baseDeDatosDePrueba(DynamicPropertyRegistry properties) {
		properties.add("spring.datasource.url", () -> System.getenv("USUARIO_TEST_DATABASE_URL"));
		properties.add("spring.datasource.username", () -> System.getenv("USUARIO_TEST_DATABASE_USERNAME"));
		properties.add("spring.datasource.password", () -> System.getenv("USUARIO_TEST_DATABASE_PASSWORD"));
	}

	@Test
	void contextLoads() {
	}

}
