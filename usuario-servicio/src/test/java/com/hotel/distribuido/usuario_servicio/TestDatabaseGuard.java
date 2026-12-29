package com.hotel.distribuido.usuario_servicio;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Properties;

/** Runs before Spring refresh: no DataSource, Flyway or test fixture may start before this check. */
public final class TestDatabaseGuard implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        verify(System.getenv("USUARIO_TEST_DATABASE_URL"),
                System.getenv("USUARIO_TEST_DATABASE_USERNAME"),
                System.getenv("USUARIO_TEST_DATABASE_PASSWORD"),
                System.getenv("USUARIO_TEST_DATABASE_ID"));
    }

    static void verify(String url, String username, String password, String expectedId) {
        if (url == null || !url.startsWith("jdbc:postgresql://") || username == null
                || username.isBlank() || password == null || password.isBlank()
                || expectedId == null || expectedId.isBlank()) {
            throw new IllegalStateException("Falta la configuracion explicita de PostgreSQL de pruebas");
        }
        Properties credentials = new Properties();
        credentials.setProperty("user", username);
        credentials.setProperty("password", password);
        try (Connection connection = DriverManager.getConnection(url, credentials)) {
            connection.setReadOnly(true);
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT shobj_description(oid, 'pg_database')
                    FROM pg_database WHERE datname = current_database()
                    """);
                 ResultSet result = statement.executeQuery()) {
                if (!result.next() || !expectedId.equals(result.getString(1))) {
                    throw new IllegalStateException("La base no esta identificada como entorno de pruebas autorizado");
                }
            } finally {
                connection.rollback();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("No se pudo verificar la identidad de la base de pruebas", e);
        }
    }
}
