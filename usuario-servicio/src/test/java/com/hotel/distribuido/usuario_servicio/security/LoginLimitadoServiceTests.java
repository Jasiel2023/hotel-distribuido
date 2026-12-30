package com.hotel.distribuido.usuario_servicio.security;

import com.hotel.distribuido.usuario_servicio.TestDatabaseGuard;
import com.hotel.distribuido.usuario_servicio.config.LoginRateLimitConfig.Propiedades;
import com.hotel.distribuido.usuario_servicio.dto.LoginRequest;
import com.hotel.distribuido.usuario_servicio.model.Cuenta;
import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import com.hotel.distribuido.usuario_servicio.model.Usuario;
import com.hotel.distribuido.usuario_servicio.repository.RolRepository;
import com.hotel.distribuido.usuario_servicio.repository.UsuarioRepository;
import com.hotel.distribuido.usuario_servicio.service.AuthService;
import com.hotel.distribuido.usuario_servicio.service.CuotaLoginAgotadaException;
import com.hotel.distribuido.usuario_servicio.service.LoginLimitadoService;
import com.hotel.distribuido.usuario_servicio.service.LoginNoDisponibleException;
import com.hotel.distribuido.usuario_servicio.service.LoginRateLimiter;
import com.hotel.distribuido.usuario_servicio.service.ReglaNegocioException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.InetAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ContextConfiguration(initializers = {TestDatabaseGuard.class, TestRedisGuard.class})
class LoginLimitadoServiceTests {

    @DynamicPropertySource
    static void recursosAislados(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("USUARIO_TEST_DATABASE_URL"));
        properties.add("spring.datasource.username", () -> System.getenv("USUARIO_TEST_DATABASE_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("USUARIO_TEST_DATABASE_PASSWORD"));
        properties.add("spring.data.redis.host", () -> System.getenv("USUARIO_TEST_REDIS_HOST"));
        properties.add("spring.data.redis.port", () -> System.getenv("USUARIO_TEST_REDIS_PORT"));
    }

    @Autowired private LoginLimitadoService login;
    @Autowired private LoginRateLimiter limiter;
    @Autowired private AuthService auth;
    @Autowired private DefaultRedisScript<List> script;
    @Autowired private StringRedisTemplate redis;
    @Autowired private Propiedades limites;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RolRepository roles;
    @Autowired private PasswordEncoder codificador;
    @Autowired private TransactionTemplate transacciones;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;

    private UUID id;
    private String correo;
    private String clave;

    @BeforeEach
    void cuentaConfirmada() {
        correo = "limite-" + UUID.randomUUID() + "@ejemplo.test";
        clave = UUID.randomUUID().toString();
        id = transacciones.execute(estado -> {
            Usuario usuario = new Usuario("Login", "Temporal", null,
                    roles.findByNombre(NombreRol.CLIENTE).orElseThrow());
            new Cuenta(correo, codificador.encode(clave), usuario);
            usuarios.saveAndFlush(usuario);
            return usuario.getId();
        });
    }

    @AfterEach
    void limpiarSoloEstaCuenta() {
        transacciones.executeWithoutResult(estado -> {
            assertEquals(1, jdbc.update("DELETE FROM cuentas WHERE usuario_id = ?", id));
            assertEquals(1, jdbc.update("DELETE FROM usuarios WHERE id = ?", id));
        });
    }

    @Test
    void exitosYFallosConsumenPresupuestoSinEmitirJwtCuandoSeAgota() throws Exception {
        OrigenConfiable origen = origenAleatorio();
        assertNotNull(login.login(new LoginRequest(correo, clave), origen).accessToken());
        for (int i = 0; i < 4; i++) {
            assertThrows(ReglaNegocioException.class,
                    () -> login.login(new LoginRequest(correo, "clave-incorrecta"), origen));
        }
        CuotaLoginAgotadaException agotada = assertThrows(CuotaLoginAgotadaException.class,
                () -> login.login(new LoginRequest(correo, clave), origen));
        assertTrue(agotada.retryAfterMillis() > 0);
        assertFalse(agotada.getMessage().contains(correo));
        // Un origen distinto no queda bloqueado globalmente por un atacante en el primero.
        assertNotNull(login.login(new LoginRequest(correo, clave), origenAleatorio()).accessToken());
    }

    @Test
    void correoInexistenteConsumeLaMismaCuotaYSinConsumoParcialAlAgotarseElPar() throws Exception {
        OrigenConfiable origen = origenAleatorio();
        String inexistente = "no-existe-" + correo;
        Set<String> anteriores = redis.keys("rl:v1:{login}:origen:*");
        for (int i = 0; i < 5; i++) {
            assertThrows(ReglaNegocioException.class,
                    () -> login.login(new LoginRequest(inexistente, clave), origen));
        }
        Set<String> origenes = redis.keys("rl:v1:{login}:origen:*");
        origenes.removeAll(anteriores);
        assertEquals(1, origenes.size());
        String key = origenes.iterator().next();
        Object tokens = redis.opsForHash().get(key, "tokens");
        assertThrows(CuotaLoginAgotadaException.class,
                () -> login.login(new LoginRequest(inexistente, clave), origen));
        assertEquals(tokens, redis.opsForHash().get(key, "tokens"));
        // La cuota del origen no se consume al denegarse por el bucket del par.
        assertNotNull(login.login(new LoginRequest(correo, clave), origen).accessToken());
    }

    @Test
    void origenCompartePresupuestoEntreCuentasPeroNingunBucketConsumeSiElOtroEstaAgotado() throws Exception {
        OrigenConfiable origen = origenAleatorio();
        Set<String> origenesAntes = redis.keys("rl:v1:{login}:origen:*");
        for (int i = 0; i < 60; i++) {
            limiter.reservar(new LoginRequest("distinto-" + i + "-" + correo, "x"), origen);
        }
        Set<String> clavesParAntes = redis.keys("rl:v1:{login}:par:*");
        assertThrows(CuotaLoginAgotadaException.class,
                () -> limiter.reservar(new LoginRequest(correo, clave), origen));
        assertEquals(clavesParAntes, redis.keys("rl:v1:{login}:par:*"));
        // Restablecer solo el bucket de origen creado por esta prueba para comprobar
        // que el par rechazado sigue teniendo sus cinco tokens completos.
        Set<String> origenPropio = redis.keys("rl:v1:{login}:origen:*");
        origenPropio.removeAll(origenesAntes);
        assertEquals(1, origenPropio.size());
        redis.delete(origenPropio.iterator().next());
        for (int i = 0; i < 5; i++) limiter.reservar(new LoginRequest(correo, clave), origen);
        assertThrows(CuotaLoginAgotadaException.class,
                () -> limiter.reservar(new LoginRequest(correo, clave), origen));
    }

    @Test
    void dosInstanciasYConcurrenciaCompartenCuotaAtomica() throws Exception {
        OrigenConfiable origen = origenAleatorio();
        try (ClienteIndependiente segundo = clienteIndependiente(Integer.parseInt(System.getenv("USUARIO_TEST_REDIS_PORT")))) {
            var pool = Executors.newFixedThreadPool(20);
            try {
                CountDownLatch inicio = new CountDownLatch(1);
                List<java.util.concurrent.Future<Boolean>> resultados = new ArrayList<>();
                for (int i = 0; i < 40; i++) {
                    LoginRateLimiter instancia = i % 2 == 0 ? limiter : segundo.limiter();
                    resultados.add(pool.submit(() -> {
                        inicio.await();
                        try {
                            instancia.reservar(new LoginRequest(correo, clave), origen);
                            return true;
                        } catch (CuotaLoginAgotadaException e) {
                            return false;
                        }
                    }));
                }
                inicio.countDown();
                int aceptados = 0;
                for (var resultado : resultados) if (resultado.get(10, TimeUnit.SECONDS)) aceptados++;
                assertEquals(5, aceptados);
            } finally {
                pool.shutdownNow();
            }
        }
        // Reiniciar la segunda instancia no repone la cuota almacenada en Redis.
        try (ClienteIndependiente reiniciado = clienteIndependiente(Integer.parseInt(System.getenv("USUARIO_TEST_REDIS_PORT")))) {
            assertThrows(CuotaLoginAgotadaException.class,
                    () -> reiniciado.limiter().reservar(new LoginRequest(correo, clave), origen));
        }
    }

    @Test
    void reponeConTiempoRedisYExpiraClavesSinDatosPersonales() throws Exception {
        OrigenConfiable origen = origenAleatorio();
        Propiedades rapidos = new Propiedades(limites.hmacSecret(), 1, Duration.ofMillis(250),
                1, Duration.ofMillis(250));
        LoginRateLimiter prueba = new LoginRateLimiter(redis, script, rapidos, System.getenv("JWT_SECRET"));
        Set<String> antes = redis.keys("rl:v1:{login}:*"); // Redis aislado y marcado por TestRedisGuard.
        prueba.reservar(new LoginRequest(correo, clave), origen);
        assertThrows(CuotaLoginAgotadaException.class, () -> prueba.reservar(new LoginRequest(correo, clave), origen));
        Set<String> claves = redis.keys("rl:v1:{login}:*");
        claves.removeAll(antes);
        assertEquals(2, claves.size());
        for (String key : claves) {
            assertFalse(key.contains(correo));
            assertFalse(key.contains("@"));
            assertFalse(key.contains(InetAddress.getByAddress(origen.direccion()).getHostAddress()));
            assertTrue(redis.getExpire(key, TimeUnit.MILLISECONDS) > 0);
        }
        Thread.sleep(300);
        prueba.reservar(new LoginRequest(correo, clave), origen);
        Thread.sleep(1350);
        for (String key : claves) assertFalse(Boolean.TRUE.equals(redis.hasKey(key)));
    }

    @Test
    void redisCaidoCierraLoginYLaRecuperacionNoNecesitaContadoresLocales() throws Exception {
        OrigenConfiable origen = origenAleatorio();
        try (ClienteIndependiente caido = clienteIndependiente(1)) {
            LoginLimitadoService fachadaCaida = new LoginLimitadoService(caido.limiter(), auth);
            assertThrows(LoginNoDisponibleException.class,
                    () -> fachadaCaida.login(new LoginRequest(correo, clave), origen));
        }
        assertNotNull(login.login(new LoginRequest(correo, clave), origen).accessToken());
    }

    @Test
    void origenNoConfiableNoPuedeSaltarLaProteccionNiActivarHttp() throws Exception {
        assertThrows(NullPointerException.class, () -> login.login(new LoginRequest(correo, clave), null));
        String jwt = auth.login(new LoginRequest(correo, clave)).accessToken();
        mvc.perform(post("/api/auth/login").header("Authorization", "Bearer " + jwt)
                        .header("X-Forwarded-For", "192.0.2.123")
                        .header("X-Real-IP", "192.0.2.123")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void secretoDeClavesDebeSerExternoSeparadoDelJwtYNoSeImprime() {
        String jwt = System.getenv("JWT_SECRET");
        assertThrows(IllegalStateException.class, () -> new LoginRateLimiter(redis, script,
                new Propiedades(jwt, 5, Duration.ofMinutes(1), 60, Duration.ofSeconds(5)), jwt));
        assertFalse(limites.toString().contains(limites.hmacSecret()));
    }

    private OrigenConfiable origenAleatorio() throws Exception {
        UUID id = UUID.randomUUID();
        byte[] bytes = new byte[16];
        java.nio.ByteBuffer.wrap(bytes).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits());
        return OrigenConfiable.desdeAdaptador(InetAddress.getByAddress(bytes));
    }

    private ClienteIndependiente clienteIndependiente(int port) {
        LettuceConnectionFactory factory = new LettuceConnectionFactory("127.0.0.1", port);
        factory.afterPropertiesSet();
        StringRedisTemplate template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        return new ClienteIndependiente(factory,
                new LoginRateLimiter(template, script, limites, System.getenv("JWT_SECRET")));
    }

    private record ClienteIndependiente(LettuceConnectionFactory factory, LoginRateLimiter limiter)
            implements AutoCloseable {
        @Override
        public void close() {
            factory.destroy();
        }
    }
}
