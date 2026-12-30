package com.hotel.distribuido.usuario_servicio;

import com.hotel.distribuido.usuario_servicio.dto.ActualizarPerfilRequest;
import com.hotel.distribuido.usuario_servicio.dto.ActualizarUsuarioAdminRequest;
import com.hotel.distribuido.usuario_servicio.dto.CambiarEstadoCuentaRequest;
import com.hotel.distribuido.usuario_servicio.dto.CambiarRolRequest;
import com.hotel.distribuido.usuario_servicio.dto.CodigoError;
import com.hotel.distribuido.usuario_servicio.dto.CrearUsuarioRequest;
import com.hotel.distribuido.usuario_servicio.dto.UsuarioResponse;
import com.hotel.distribuido.usuario_servicio.model.Cuenta;
import com.hotel.distribuido.usuario_servicio.model.EstadoCuenta;
import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import com.hotel.distribuido.usuario_servicio.model.Usuario;
import com.hotel.distribuido.usuario_servicio.repository.RolRepository;
import com.hotel.distribuido.usuario_servicio.repository.CuentaRepository;
import com.hotel.distribuido.usuario_servicio.repository.UsuarioRepository;
import com.hotel.distribuido.usuario_servicio.service.IdentidadAutenticada;
import com.hotel.distribuido.usuario_servicio.service.ReglaNegocioException;
import com.hotel.distribuido.usuario_servicio.service.UsuarioService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@EnabledIfEnvironmentVariable(named = "USUARIO_TEST_DATABASE_URL", matches = "jdbc:postgresql:.*")
class UsuarioServiceConcurrentTests {

    @DynamicPropertySource
    static void baseDeDatosDePrueba(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("USUARIO_TEST_DATABASE_URL"));
        properties.add("spring.datasource.username", () -> System.getenv("USUARIO_TEST_DATABASE_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("USUARIO_TEST_DATABASE_PASSWORD"));
    }

    @Autowired private UsuarioService servicio;
    @Autowired private RolRepository roles;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private CuentaRepository cuentas;
    @Autowired private PasswordEncoder codificador;
    @Autowired private TransactionTemplate transacciones;
    @Autowired private JdbcTemplate jdbc;

    private UUID usuarioId;
    private UUID cuentaId;
    private Long versionInicial;
    private final List<UUID[]> administradoresDePrueba = new ArrayList<>();
    private final List<String> correosDePrueba = new ArrayList<>();

    @BeforeEach
    void crearUnicamenteElUsuarioDeEstaPrueba() {
        transacciones.executeWithoutResult(estado -> {
            Usuario usuario = new Usuario("Inicial", "Prueba", null,
                    roles.findByNombre(NombreRol.CLIENTE).orElseThrow());
            Cuenta cuenta = new Cuenta("concurrencia-" + UUID.randomUUID() + "@ejemplo.test",
                    codificador.encode(UUID.randomUUID().toString()), usuario);
            usuarios.saveAndFlush(usuario);
            usuarioId = usuario.getId();
            cuentaId = cuenta.getId();
            versionInicial = usuario.getVersion();
        });
    }

    @AfterEach
    void eliminarSoloElUsuarioCreadoPorEstaPrueba() {
        transacciones.executeWithoutResult(estado -> {
            for (String correo : correosDePrueba) {
                cuentas.findByCorreo(correo).ifPresent(cuenta -> {
                    assertEquals(1, jdbc.update("DELETE FROM cuentas WHERE id = ?", cuenta.getId()));
                    assertEquals(1, jdbc.update("DELETE FROM usuarios WHERE id = ?", cuenta.getUsuario().getId()));
                });
            }
            for (UUID[] ids : administradoresDePrueba) {
                assertEquals(1, jdbc.update("DELETE FROM cuentas WHERE id = ?", ids[1]));
                assertEquals(1, jdbc.update("DELETE FROM usuarios WHERE id = ?", ids[0]));
            }
            if (usuarioId != null && cuentaId != null) {
                assertEquals(1, jdbc.update("DELETE FROM cuentas WHERE id = ?", cuentaId));
                assertEquals(1, jdbc.update("DELETE FROM usuarios WHERE id = ?", usuarioId));
            }
        });
    }

    @Test
    void dosEdicionesSimultaneasConLaMismaVersionNoPierdenDatos() throws Exception {
        IdentidadAutenticada actor = new IdentidadAutenticada(usuarioId);
        CountDownLatch preparados = new CountDownLatch(2);
        CountDownLatch empezar = new CountDownLatch(1);

        Callable<Boolean> primera = intentoDeCambio(actor, "Primera", preparados, empezar);
        Callable<Boolean> segunda = intentoDeCambio(actor, "Segunda", preparados, empezar);
        try (ExecutorService ejecutor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> resultadoUno = ejecutor.submit(primera);
            Future<Boolean> resultadoDos = ejecutor.submit(segunda);
            assertTrue(preparados.await(10, TimeUnit.SECONDS));
            empezar.countDown();
            int exitos = (resultadoUno.get(20, TimeUnit.SECONDS) ? 1 : 0)
                    + (resultadoDos.get(20, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, exitos);
        }

        UsuarioResponse guardado = servicio.consultarPorId(actor, usuarioId);
        assertTrue(guardado.nombre().equals("Primera") || guardado.nombre().equals("Segunda"));
        assertEquals(versionInicial + 1, guardado.version());
    }

    @Test
    void dosAdministradoresNoPuedenSuspenderseMutuamenteALaVez() throws Exception {
        UUID[] primero = crearAdministradorDePrueba();
        UUID[] segundo = crearAdministradorDePrueba();
        IdentidadAutenticada actorUno = new IdentidadAutenticada(primero[0]);
        IdentidadAutenticada actorDos = new IdentidadAutenticada(segundo[0]);
        UsuarioResponse estadoUno = servicio.consultarPorId(actorUno, primero[0]);
        UsuarioResponse estadoDos = servicio.consultarPorId(actorDos, segundo[0]);
        CountDownLatch preparados = new CountDownLatch(2);
        CountDownLatch empezar = new CountDownLatch(1);

        Callable<Boolean> suspenderUno = intentoDeSuspension(actorDos, primero[0], estadoUno.versionCuenta(),
                preparados, empezar);
        Callable<Boolean> suspenderDos = intentoDeSuspension(actorUno, segundo[0], estadoDos.versionCuenta(),
                preparados, empezar);
        try (ExecutorService ejecutor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> resultadoUno = ejecutor.submit(suspenderUno);
            Future<Boolean> resultadoDos = ejecutor.submit(suspenderDos);
            assertTrue(preparados.await(10, TimeUnit.SECONDS));
            empezar.countDown();
            assertNotEquals(resultadoUno.get(20, TimeUnit.SECONDS), resultadoDos.get(20, TimeUnit.SECONDS));
        }

        transacciones.executeWithoutResult(estado -> assertEquals(1,
                usuarios.contarPorRolYEstado(NombreRol.ADMINISTRADOR, EstadoCuenta.ACTIVA)));
    }

    @Test
    void perfilConcurrenteConSuspensionNuncaConfirmaDespuesDeLaRevocacion() throws Exception {
        UUID[] administrador = crearAdministradorDePrueba();
        IdentidadAutenticada actorAdmin = new IdentidadAutenticada(administrador[0]);
        IdentidadAutenticada cliente = new IdentidadAutenticada(usuarioId);
        UsuarioResponse antes = servicio.consultarPorId(cliente, usuarioId);
        CountDownLatch preparados = new CountDownLatch(2);
        CountDownLatch empezar = new CountDownLatch(1);
        try (ExecutorService ejecutor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> perfil = ejecutor.submit(() -> {
                esperarInicio(preparados, empezar);
                try {
                    servicio.actualizarPerfil(cliente,
                            new ActualizarPerfilRequest("Cambio", "Prueba", null, antes.version()));
                    return true;
                } catch (ReglaNegocioException e) {
                    assertEquals(CodigoError.NO_AUTORIZADO, e.getError().codigo());
                    return false;
                }
            });
            Future<Void> suspension = ejecutor.submit((Callable<Void>) () -> {
                esperarInicio(preparados, empezar);
                servicio.cambiarEstado(actorAdmin, usuarioId,
                        new CambiarEstadoCuentaRequest(EstadoCuenta.SUSPENDIDA, antes.versionCuenta()));
                return null;
            });
            assertTrue(preparados.await(10, TimeUnit.SECONDS));
            empezar.countDown();
            boolean perfilConfirmado = perfil.get(20, TimeUnit.SECONDS);
            suspension.get(20, TimeUnit.SECONDS);
            UsuarioResponse finalUsuario = servicio.consultarPorId(actorAdmin, usuarioId);
            assertEquals(EstadoCuenta.SUSPENDIDA, finalUsuario.estado());
            assertEquals(perfilConfirmado ? "Cambio" : "Inicial", finalUsuario.nombre());
        }
    }

    @Test
    void operacionAdministrativaConcurrenteConDegradacionNoUsaPermisosRevocados() throws Exception {
        UUID[] primero = crearAdministradorDePrueba();
        UUID[] segundo = crearAdministradorDePrueba();
        IdentidadAutenticada actorUno = new IdentidadAutenticada(primero[0]);
        IdentidadAutenticada actorDos = new IdentidadAutenticada(segundo[0]);
        UsuarioResponse adminUno = servicio.consultarPorId(actorUno, primero[0]);
        UsuarioResponse cliente = servicio.consultarPorId(actorUno, usuarioId);
        CountDownLatch preparados = new CountDownLatch(2);
        CountDownLatch empezar = new CountDownLatch(1);
        try (ExecutorService ejecutor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> operacion = ejecutor.submit(() -> {
                esperarInicio(preparados, empezar);
                try {
                    servicio.actualizarUsuarioAdmin(actorUno, usuarioId,
                            new ActualizarUsuarioAdminRequest("Cambio", "Prueba", null, cliente.version()));
                    return true;
                } catch (ReglaNegocioException e) {
                    assertEquals(CodigoError.NO_AUTORIZADO, e.getError().codigo());
                    return false;
                }
            });
            Future<Void> degradacion = ejecutor.submit((Callable<Void>) () -> {
                esperarInicio(preparados, empezar);
                servicio.cambiarRol(actorDos, primero[0],
                        new CambiarRolRequest(NombreRol.CLIENTE, adminUno.version()));
                return null;
            });
            assertTrue(preparados.await(10, TimeUnit.SECONDS));
            empezar.countDown();
            boolean cambioConfirmado = operacion.get(20, TimeUnit.SECONDS);
            degradacion.get(20, TimeUnit.SECONDS);
            assertEquals(cambioConfirmado ? "Cambio" : "Inicial",
                    servicio.consultarPorId(actorDos, usuarioId).nombre());
            assertEquals(NombreRol.CLIENTE, servicio.consultarPorId(actorDos, primero[0]).rol());
        }
    }

    @Test
    void altasConcurrentesConCorreoIgualDejanUnaSolaCuenta() throws Exception {
        comprobarAltasDuplicadas(false);
    }

    @Test
    void altasConcurrentesConCedulaIgualDejanUnSoloUsuario() throws Exception {
        comprobarAltasDuplicadas(true);
    }

    private void comprobarAltasDuplicadas(boolean mismaCedula) throws Exception {
        UUID[] administrador = crearAdministradorDePrueba();
        IdentidadAutenticada actor = new IdentidadAutenticada(administrador[0]);
        String sufijo = UUID.randomUUID().toString().substring(0, 20);
        String primerCorreo = "carrera-" + sufijo + "@ejemplo.test";
        String segundoCorreo = mismaCedula ? "otra-" + sufijo + "@ejemplo.test" : primerCorreo;
        correosDePrueba.add(primerCorreo);
        if (mismaCedula) {
            correosDePrueba.add(segundoCorreo);
        }
        String cedula = "CED-" + sufijo;
        CountDownLatch preparados = new CountDownLatch(2);
        CountDownLatch empezar = new CountDownLatch(1);
        try (ExecutorService ejecutor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> primero = ejecutor.submit(intentoDeAlta(actor, primerCorreo, cedula,
                    mismaCedula ? CodigoError.CEDULA_DUPLICADA : CodigoError.CORREO_DUPLICADO,
                    preparados, empezar));
            Future<Boolean> segundo = ejecutor.submit(intentoDeAlta(actor, segundoCorreo, cedula,
                    mismaCedula ? CodigoError.CEDULA_DUPLICADA : CodigoError.CORREO_DUPLICADO,
                    preparados, empezar));
            assertTrue(preparados.await(10, TimeUnit.SECONDS));
            empezar.countDown();
            assertNotEquals(primero.get(20, TimeUnit.SECONDS), segundo.get(20, TimeUnit.SECONDS));
        }
        transacciones.executeWithoutResult(estado -> {
            assertEquals(3, usuarios.count()); // cliente inicial, administrador y una alta
            assertEquals(3, cuentas.count());
            assertTrue(usuarios.existsByCedula(cedula));
        });
    }

    private Callable<Boolean> intentoDeAlta(IdentidadAutenticada actor, String correo, String cedula,
                                             CodigoError esperado, CountDownLatch preparados,
                                             CountDownLatch empezar) {
        return () -> {
            esperarInicio(preparados, empezar);
            try {
                servicio.crearUsuario(actor, new CrearUsuarioRequest("Alta", "Prueba", cedula,
                        correo, UUID.randomUUID().toString(), NombreRol.CLIENTE));
                return true;
            } catch (ReglaNegocioException e) {
                assertEquals(esperado, e.getError().codigo());
                return false;
            }
        };
    }

    private void esperarInicio(CountDownLatch preparados, CountDownLatch empezar) throws InterruptedException {
        preparados.countDown();
        if (!empezar.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("No se iniciaron ambas operaciones");
        }
    }

    private UUID[] crearAdministradorDePrueba() {
        UUID[] ids = transacciones.execute(estado -> {
            Usuario usuario = new Usuario("Admin", "Temporal", null,
                    roles.findByNombre(NombreRol.ADMINISTRADOR).orElseThrow());
            Cuenta cuenta = new Cuenta("admin-concurrencia-" + UUID.randomUUID() + "@ejemplo.test",
                    codificador.encode(UUID.randomUUID().toString()), usuario);
            usuarios.saveAndFlush(usuario);
            return new UUID[]{usuario.getId(), cuenta.getId()};
        });
        administradoresDePrueba.add(ids);
        return ids;
    }

    private Callable<Boolean> intentoDeSuspension(IdentidadAutenticada actor, UUID destino, Long version,
                                                  CountDownLatch preparados, CountDownLatch empezar) {
        return () -> {
            preparados.countDown();
            if (!empezar.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("No se iniciaron ambas operaciones");
            }
            try {
                servicio.cambiarEstado(actor, destino,
                        new CambiarEstadoCuentaRequest(EstadoCuenta.SUSPENDIDA, version));
                return true;
            } catch (ReglaNegocioException e) {
                assertTrue(e.getError().codigo() == CodigoError.NO_AUTORIZADO
                        || e.getError().codigo() == CodigoError.ULTIMO_ADMINISTRADOR);
                return false;
            }
        };
    }

    private Callable<Boolean> intentoDeCambio(IdentidadAutenticada actor, String nombre,
                                               CountDownLatch preparados, CountDownLatch empezar) {
        return () -> {
            preparados.countDown();
            if (!empezar.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("No se iniciaron ambas operaciones");
            }
            try {
                servicio.actualizarPerfil(actor,
                        new ActualizarPerfilRequest(nombre, "Prueba", null, versionInicial));
                return true;
            } catch (ReglaNegocioException e) {
                assertEquals(CodigoError.VERSION_DESACTUALIZADA, e.getError().codigo());
                return false;
            }
        };
    }
}
