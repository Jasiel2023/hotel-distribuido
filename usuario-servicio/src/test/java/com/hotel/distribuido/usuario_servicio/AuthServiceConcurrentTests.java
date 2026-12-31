package com.hotel.distribuido.usuario_servicio;

import com.hotel.distribuido.usuario_servicio.dto.CambiarEstadoCuentaRequest;
import com.hotel.distribuido.usuario_servicio.dto.CambiarRolRequest;
import com.hotel.distribuido.usuario_servicio.dto.CodigoError;
import com.hotel.distribuido.usuario_servicio.dto.LoginRequest;
import com.hotel.distribuido.usuario_servicio.dto.LoginResponse;
import com.hotel.distribuido.usuario_servicio.dto.UsuarioResponse;
import com.hotel.distribuido.usuario_servicio.model.Cuenta;
import com.hotel.distribuido.usuario_servicio.model.EstadoCuenta;
import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import com.hotel.distribuido.usuario_servicio.model.Usuario;
import com.hotel.distribuido.usuario_servicio.repository.CuentaRepository;
import com.hotel.distribuido.usuario_servicio.repository.RolRepository;
import com.hotel.distribuido.usuario_servicio.repository.UsuarioRepository;
import com.hotel.distribuido.usuario_servicio.service.AuthService;
import com.hotel.distribuido.usuario_servicio.service.IdentidadAutenticada;
import com.hotel.distribuido.usuario_servicio.service.ReglaNegocioException;
import com.hotel.distribuido.usuario_servicio.service.UsuarioService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@EnabledIfEnvironmentVariable(named = "USUARIO_TEST_DATABASE_URL", matches = "jdbc:postgresql:.*")
class AuthServiceConcurrentTests {

    @DynamicPropertySource
    static void baseDeDatosDePrueba(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("USUARIO_TEST_DATABASE_URL"));
        properties.add("spring.datasource.username", () -> System.getenv("USUARIO_TEST_DATABASE_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("USUARIO_TEST_DATABASE_PASSWORD"));
    }

    @Autowired private CuentaRepository cuentas;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private EntityManager entityManager;
    @Autowired private PasswordEncoder codificador;
    @Autowired private JwtEncoder jwtEncoder;
    @Autowired private UsuarioService usuarioService;
    @Autowired private TransactionTemplate transacciones;
    @Autowired private JdbcTemplate jdbc;

    private final List<UUID[]> usuariosDePrueba = new ArrayList<>();
    private UUID adminId;
    private UUID destinoId;
    private String correo;
    private String clave;

    @BeforeEach
    void prepararActoresConfirmados() {
        clave = UUID.randomUUID().toString();
        correo = "login-carrera-" + UUID.randomUUID() + "@ejemplo.test";
        adminId = crearAdministrador("admin-" + UUID.randomUUID() + "@ejemplo.test", UUID.randomUUID().toString());
        destinoId = crearAdministrador(correo, clave);
    }

    @AfterEach
    void eliminarUnicamenteActoresDeEstaPrueba() {
        transacciones.executeWithoutResult(estado -> {
            for (UUID[] ids : usuariosDePrueba) {
                assertEquals(1, jdbc.update("DELETE FROM cuentas WHERE id = ?", ids[1]));
                assertEquals(1, jdbc.update("DELETE FROM usuarios WHERE id = ?", ids[0]));
            }
        });
    }

    @Test
    void suspensionConfirmadaAntesDeLaDecisionFinalRechazaLogin() throws Exception {
        revocarAntesDeDecisionFinal(true);
    }

    @Test
    void degradacionConfirmadaAntesDeLaDecisionFinalEmiteRolActual() throws Exception {
        revocarAntesDeDecisionFinal(false);
    }

    @Test
    void loginConLocksConfirmaAntesDeLaSuspension() throws Exception {
        loginAntesDeRevocacion(true);
    }

    @Test
    void loginConLocksConfirmaAntesDeLaDegradacion() throws Exception {
        loginAntesDeRevocacion(false);
    }

    @Test
    void cambioDeHashDuranteBcryptRechazaCredencialesAntiguas() throws Exception {
        CountDownLatch comprobado = new CountDownLatch(1);
        CountDownLatch continuar = new CountDownLatch(1);
        AuthService login = authConPausaDespuesDeBcrypt(comprobado, continuar);
        try (ExecutorService ejecutor = Executors.newSingleThreadExecutor()) {
            Future<LoginResponse> pendiente = ejecutor.submit(() -> transacciones.execute(
                    estado -> login.login(new LoginRequest(correo, clave))));
            try {
                assertTrue(comprobado.await(10, TimeUnit.SECONDS));
                transacciones.executeWithoutResult(estado -> {
                    usuarios.bloquearPorId(destinoId).orElseThrow();
                    Cuenta bloqueada = cuentas.bloquearPorUsuarioId(destinoId).orElseThrow();
                    bloqueada.actualizarClaveHash(codificador.encode(UUID.randomUUID().toString()));
                    cuentas.saveAndFlush(bloqueada);
                });
            } finally {
                continuar.countDown();
            }
            assertCredencialesInvalidas(pendiente);
        }
    }

    private void revocarAntesDeDecisionFinal(boolean suspension) throws Exception {
        CountDownLatch comprobado = new CountDownLatch(1);
        CountDownLatch continuar = new CountDownLatch(1);
        AuthService login = authConPausaDespuesDeBcrypt(comprobado, continuar);
        try (ExecutorService ejecutor = Executors.newSingleThreadExecutor()) {
            Future<LoginResponse> pendiente = ejecutor.submit(() -> transacciones.execute(
                    estado -> login.login(new LoginRequest(correo, clave))));
            try {
                assertTrue(comprobado.await(10, TimeUnit.SECONDS));
                revocar(suspension);
            } finally {
                continuar.countDown();
            }
            if (suspension) {
                assertCredencialesInvalidas(pendiente);
            } else {
                assertRolFirmado(NombreRol.CLIENTE, pendiente.get(10, TimeUnit.SECONDS));
            }
        }
    }

    private void loginAntesDeRevocacion(boolean suspension) throws Exception {
        CountDownLatch antesDeFirmar = new CountDownLatch(1);
        CountDownLatch continuar = new CountDownLatch(1);
        JwtEncoder firmaPausada = parametros -> {
            antesDeFirmar.countDown();
            esperar(continuar);
            return jwtEncoder.encode(parametros);
        };
        AuthService login = new AuthService(cuentas, usuarios, entityManager, codificador, firmaPausada,
                "hotel-distribuido", "hotel-api");
        AtomicInteger backendRevocacion = new AtomicInteger();
        CountDownLatch revocacionIniciada = new CountDownLatch(1);
        try (ExecutorService ejecutor = Executors.newFixedThreadPool(2)) {
            Future<LoginResponse> primero = ejecutor.submit(() -> transacciones.execute(
                    estado -> login.login(new LoginRequest(correo, clave))));
            Future<?> segundo = null;
            try {
                assertTrue(antesDeFirmar.await(10, TimeUnit.SECONDS));
                segundo = ejecutor.submit(() -> transacciones.executeWithoutResult(estado -> {
                    backendRevocacion.set(jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
                    revocacionIniciada.countDown();
                    revocar(suspension);
                }));
                assertTrue(revocacionIniciada.await(10, TimeUnit.SECONDS));
                // Observa en PostgreSQL que T2 espera un bloqueo real de T1, no solo un latch Java.
                assertTrue(esperarBloqueoEnPostgresql(backendRevocacion.get()));
            } finally {
                continuar.countDown();
            }
            assertRolFirmado(NombreRol.ADMINISTRADOR, primero.get(10, TimeUnit.SECONDS));
            segundo.get(10, TimeUnit.SECONDS);
            UsuarioResponse finalUsuario = usuarioService.consultarPorId(new IdentidadAutenticada(adminId), destinoId);
            assertEquals(suspension ? EstadoCuenta.SUSPENDIDA : EstadoCuenta.ACTIVA, finalUsuario.estado());
            assertEquals(suspension ? NombreRol.ADMINISTRADOR : NombreRol.CLIENTE, finalUsuario.rol());
        }
    }

    private boolean esperarBloqueoEnPostgresql(int backend) throws InterruptedException {
        long limite = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (System.nanoTime() < limite) {
            String espera = jdbc.queryForObject(
                    "SELECT wait_event_type FROM pg_stat_activity WHERE pid = ?", String.class, backend);
            if ("Lock".equals(espera)) {
                return true;
            }
            Thread.sleep(20);
        }
        return false;
    }

    private AuthService authConPausaDespuesDeBcrypt(CountDownLatch comprobado, CountDownLatch continuar) {
        PasswordEncoder instrumento = new PasswordEncoder() {
            @Override
            public String encode(CharSequence rawPassword) {
                return codificador.encode(rawPassword);
            }

            @Override
            public boolean matches(CharSequence rawPassword, String encodedPassword) {
                boolean coincide = codificador.matches(rawPassword, encodedPassword);
                comprobado.countDown();
                esperar(continuar);
                return coincide;
            }
        };
        // La instancia manual se invoca dentro de TransactionTemplate: cada hilo tiene
        // transaccion real y confirmacion independiente, sin @Transactional en el test.
        return new AuthService(cuentas, usuarios, entityManager, instrumento, jwtEncoder,
                "hotel-distribuido", "hotel-api");
    }

    private void revocar(boolean suspension) {
        IdentidadAutenticada actor = new IdentidadAutenticada(adminId);
        UsuarioResponse anterior = usuarioService.consultarPorId(actor, destinoId);
        if (suspension) {
            usuarioService.cambiarEstado(actor, destinoId,
                    new CambiarEstadoCuentaRequest(EstadoCuenta.SUSPENDIDA, anterior.versionCuenta()));
        } else {
            usuarioService.cambiarRol(actor, destinoId,
                    new CambiarRolRequest(NombreRol.CLIENTE, anterior.version()));
        }
    }

    private void assertCredencialesInvalidas(Future<LoginResponse> pendiente) throws Exception {
        ExecutionException fallido = org.junit.jupiter.api.Assertions.assertThrows(ExecutionException.class,
                () -> pendiente.get(10, TimeUnit.SECONDS));
        ReglaNegocioException error = assertInstanceOf(ReglaNegocioException.class, fallido.getCause());
        assertEquals(CodigoError.NO_AUTORIZADO, error.getError().codigo());
        assertEquals("Credenciales invalidas", error.getError().mensaje());
    }

    private void assertRolFirmado(NombreRol rol, LoginResponse response) {
        assertEquals(List.of(rol), response.usuario().roles());
        var decodificador = NimbusJwtDecoder.withSecretKey(new SecretKeySpec(
                System.getenv("JWT_SECRET").getBytes(StandardCharsets.UTF_8), "HmacSHA256")).build();
        assertEquals(List.of(rol.name()), decodificador.decode(response.accessToken())
                .getClaimAsStringList("roles"));
    }

    private UUID crearAdministrador(String correoCuenta, String claveCuenta) {
        UUID[] ids = transacciones.execute(estado -> {
            Usuario usuario = new Usuario("Admin", "Prueba", null,
                    roles.findByNombre(NombreRol.ADMINISTRADOR).orElseThrow());
            Cuenta cuenta = new Cuenta(correoCuenta, codificador.encode(claveCuenta), usuario);
            usuarios.saveAndFlush(usuario);
            return new UUID[]{usuario.getId(), cuenta.getId()};
        });
        usuariosDePrueba.add(ids);
        return ids[0];
    }

    private static void esperar(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Tiempo agotado en la coordinacion de transacciones");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Prueba interrumpida", e);
        }
    }
}
