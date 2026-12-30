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
import com.hotel.distribuido.usuario_servicio.model.Rol;
import com.hotel.distribuido.usuario_servicio.model.Usuario;
import com.hotel.distribuido.usuario_servicio.repository.CuentaRepository;
import com.hotel.distribuido.usuario_servicio.repository.RolRepository;
import com.hotel.distribuido.usuario_servicio.repository.UsuarioRepository;
import com.hotel.distribuido.usuario_servicio.service.IdentidadAutenticada;
import com.hotel.distribuido.usuario_servicio.service.ReglaNegocioException;
import com.hotel.distribuido.usuario_servicio.service.UsuarioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@Transactional
@EnabledIfEnvironmentVariable(named = "USUARIO_TEST_DATABASE_URL", matches = "jdbc:postgresql:.*")
class UsuarioServiceTests {

    @DynamicPropertySource
    static void baseDeDatosDePrueba(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("USUARIO_TEST_DATABASE_URL"));
        properties.add("spring.datasource.username", () -> System.getenv("USUARIO_TEST_DATABASE_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("USUARIO_TEST_DATABASE_PASSWORD"));
    }

    @Autowired private UsuarioService servicio;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private CuentaRepository cuentas;
    @Autowired private RolRepository roles;
    @Autowired private PasswordEncoder codificador;
    @Autowired private ObjectMapper json;

    private IdentidadAutenticada admin;

    @BeforeEach
    void crearActorAdministradorSoloParaLaPrueba() {
        Rol rol = roles.findByNombre(NombreRol.ADMINISTRADOR).orElseThrow();
        Usuario usuario = new Usuario("Admin", "Prueba", null, rol);
        new Cuenta("admin-" + UUID.randomUUID() + "@ejemplo.test",
                codificador.encode(UUID.randomUUID().toString()), usuario);
        usuarios.saveAndFlush(usuario);
        admin = new IdentidadAutenticada(usuario.getId());
    }

    @Test
    void creaUsuarioConBcryptYRespuestaSinHash() {
        String clave = UUID.randomUUID().toString();
        CrearUsuarioRequest request = new CrearUsuarioRequest("Ana", "Paz", "CED-TEST-1",
                "  ANA@EJEMPLO.TEST ", clave, NombreRol.CLIENTE);

        UsuarioResponse creado = servicio.crearUsuario(admin, request);
        Cuenta persistida = cuentas.findByCorreo("ana@ejemplo.test").orElseThrow();

        assertEquals(NombreRol.CLIENTE, creado.rol());
        assertEquals(EstadoCuenta.ACTIVA, creado.estado());
        assertEquals("ana@ejemplo.test", creado.correo());
        assertNotEquals(clave, persistida.getClaveHash());
        assertTrue(codificador.matches(clave, persistida.getClaveHash()));
        assertFalse(request.toString().contains(clave));
        String respuestaJson = json.writeValueAsString(creado);
        assertFalse(respuestaJson.contains("claveHash"));
        assertFalse(respuestaJson.contains(persistida.getClaveHash()));
    }

    @Test
    void altaAcepta72BytesYRechazaElSufijo() {
        String claveLimite = "p".repeat(72);
        UsuarioResponse creado = servicio.crearUsuario(admin,
                new CrearUsuarioRequest("Ana", "Paz", null, "limite@ejemplo.test",
                        claveLimite, NombreRol.CLIENTE));
        assertTrue(codificador.matches(claveLimite, cuentas.findByCorreo(creado.correo())
                .orElseThrow().getClaveHash()));
        assertError(CodigoError.DATOS_INVALIDOS,
                () -> servicio.crearUsuario(admin,
                        new CrearUsuarioRequest("Ana", "Paz", null, "sobre-limite@ejemplo.test",
                                claveLimite + "x", NombreRol.CLIENTE)));
    }

    @Test
    void listaConsultaRolesYRespetaTitularidad() {
        UsuarioResponse cliente = crear(NombreRol.CLIENTE, "cliente-uno@ejemplo.test", null);
        IdentidadAutenticada actorCliente = new IdentidadAutenticada(cliente.id());

        assertEquals(cliente.id(), servicio.consultarPorId(actorCliente, cliente.id()).id());
        assertEquals(2, servicio.listar(admin, PageRequest.of(0, 1)).getTotalElements());
        assertEquals(1, servicio.listar(admin, PageRequest.of(0, 1)).getNumberOfElements());
        assertEquals(List.of(NombreRol.CLIENTE, NombreRol.RECEPCIONISTA, NombreRol.ADMINISTRADOR),
                servicio.consultarRoles(admin));
        assertError(CodigoError.NO_AUTORIZADO,
                () -> servicio.consultarPorId(actorCliente, admin.usuarioId()));
        assertError(CodigoError.NO_AUTORIZADO,
                () -> servicio.listar(actorCliente, PageRequest.of(0, 10)));
        assertError(CodigoError.NO_AUTORIZADO, () -> servicio.consultarRoles(actorCliente));
        assertError(CodigoError.NO_AUTORIZADO,
                () -> servicio.consultarPorId(actorCliente, UUID.randomUUID()));
        assertError(CodigoError.DATOS_INVALIDOS,
                () -> servicio.listar(admin, PageRequest.of(0, 101)));
    }

    @Test
    void actualizacionDePerfilNoCambiaRolNiEstadoYAdminPuedeActualizarDatos() {
        UsuarioResponse cliente = crear(NombreRol.CLIENTE, "perfil@ejemplo.test", null);
        IdentidadAutenticada actorCliente = new IdentidadAutenticada(cliente.id());

        UsuarioResponse propio = servicio.actualizarPerfil(actorCliente,
                new ActualizarPerfilRequest(" Nuevo ", " Apellido ", "CED-2", cliente.version()));
        assertEquals("Nuevo", propio.nombre());
        assertEquals(NombreRol.CLIENTE, propio.rol());
        assertEquals(EstadoCuenta.ACTIVA, propio.estado());
        assertTrue(propio.version() > cliente.version());

        UsuarioResponse actualizado = servicio.actualizarUsuarioAdmin(admin, cliente.id(),
                new ActualizarUsuarioAdminRequest("Otra", "Persona", null, propio.version()));
        assertEquals("Otra", actualizado.nombre());
        assertEquals(NombreRol.CLIENTE, actualizado.rol());
        assertEquals(EstadoCuenta.ACTIVA, actualizado.estado());
        assertEquals(null, actualizado.cedula());
        assertError(CodigoError.NO_AUTORIZADO, () -> servicio.actualizarUsuarioAdmin(actorCliente,
                admin.usuarioId(), new ActualizarUsuarioAdminRequest("X", "Y", null, 0L)));
    }

    @Test
    void rechazaDuplicadosYDatosInvalidosSinCrearMasUsuarios() {
        UsuarioResponse existente = crear(NombreRol.CLIENTE, "  DUPLICADO@EJEMPLO.TEST ", "CED-UNICIDAD");
        assertError(CodigoError.CORREO_DUPLICADO,
                () -> crear(NombreRol.CLIENTE, "duplicado@ejemplo.test", null));
        assertError(CodigoError.CEDULA_DUPLICADA,
                () -> crear(NombreRol.CLIENTE, "otro@ejemplo.test", "CED-UNICIDAD"));
        assertError(CodigoError.DATOS_INVALIDOS,
                () -> servicio.crearUsuario(admin,
                        new CrearUsuarioRequest("", "Paz", null, "nuevo@ejemplo.test",
                                UUID.randomUUID().toString(), NombreRol.CLIENTE)));
        assertError(CodigoError.DATOS_INVALIDOS,
                () -> servicio.crearUsuario(admin,
                        new CrearUsuarioRequest("Ana", "Paz", null, "nuevo@ejemplo.test",
                                "corta", NombreRol.CLIENTE)));
        assertError(CodigoError.DATOS_INVALIDOS,
                () -> servicio.crearUsuario(admin,
                        new CrearUsuarioRequest("Ana", "Paz", null, "nuevo@ejemplo.test",
                                "$2b$12$" + "a".repeat(53), NombreRol.CLIENTE)));
        UsuarioResponse otro = crear(NombreRol.CLIENTE, "libre@ejemplo.test", null);
        assertError(CodigoError.CEDULA_DUPLICADA,
                () -> servicio.actualizarPerfil(new IdentidadAutenticada(otro.id()),
                        new ActualizarPerfilRequest("Ana", "Paz", existente.cedula(), otro.version())));
        assertEquals(null, servicio.consultarPorId(admin, otro.id()).cedula());
        assertEquals(3, usuarios.count());
        assertEquals(3, cuentas.count());
    }

    @Test
    void protegeAlUltimoAdministradorEnCambioDeRolYSuspension() {
        UsuarioResponse actual = servicio.consultarPorId(admin, admin.usuarioId());
        assertError(CodigoError.ULTIMO_ADMINISTRADOR,
                () -> servicio.cambiarRol(admin, actual.id(),
                        new CambiarRolRequest(NombreRol.CLIENTE, actual.version())));
        assertError(CodigoError.ULTIMO_ADMINISTRADOR,
                () -> servicio.cambiarEstado(admin, actual.id(),
                        new CambiarEstadoCuentaRequest(EstadoCuenta.SUSPENDIDA, actual.versionCuenta())));

        UsuarioResponse segundoAdmin = crear(NombreRol.ADMINISTRADOR, "segundo-admin@ejemplo.test", null);
        UsuarioResponse suspendido = servicio.cambiarEstado(admin, actual.id(),
                new CambiarEstadoCuentaRequest(EstadoCuenta.SUSPENDIDA, actual.versionCuenta()));
        assertEquals(EstadoCuenta.SUSPENDIDA, suspendido.estado());
        assertError(CodigoError.NO_AUTORIZADO, () -> servicio.consultarRoles(admin));

        IdentidadAutenticada actorSegundo = new IdentidadAutenticada(segundoAdmin.id());
        UsuarioResponse reactivado = servicio.cambiarEstado(actorSegundo, actual.id(),
                new CambiarEstadoCuentaRequest(EstadoCuenta.ACTIVA, suspendido.versionCuenta()));
        assertEquals(EstadoCuenta.ACTIVA, reactivado.estado());
        UsuarioResponse demovido = servicio.cambiarRol(actorSegundo, actual.id(),
                new CambiarRolRequest(NombreRol.RECEPCIONISTA, reactivado.version()));
        assertEquals(NombreRol.RECEPCIONISTA, demovido.rol());
        assertError(CodigoError.NO_AUTORIZADO, () -> servicio.consultarRoles(admin));
        assertEquals(1, usuarios.contarPorRolYEstado(NombreRol.ADMINISTRADOR, EstadoCuenta.ACTIVA));
    }

    @Test
    void bloqueaActorSinAutenticacionClienteYSuspendido() {
        UsuarioResponse cliente = crear(NombreRol.CLIENTE, "acceso@ejemplo.test", null);
        IdentidadAutenticada actorCliente = new IdentidadAutenticada(cliente.id());
        assertError(CodigoError.NO_AUTORIZADO, () -> servicio.crearUsuario(actorCliente,
                solicitud(NombreRol.ADMINISTRADOR, "prohibido@ejemplo.test", null)));
        assertError(CodigoError.NO_AUTORIZADO, () -> servicio.listar(null, PageRequest.of(0, 10)));
        assertError(CodigoError.NO_AUTORIZADO,
                () -> servicio.listar(new IdentidadAutenticada(UUID.randomUUID()), PageRequest.of(0, 10)));

        UsuarioResponse suspendido = servicio.cambiarEstado(admin, cliente.id(),
                new CambiarEstadoCuentaRequest(EstadoCuenta.SUSPENDIDA, cliente.versionCuenta()));
        assertEquals(EstadoCuenta.SUSPENDIDA, suspendido.estado());
        assertError(CodigoError.NO_AUTORIZADO,
                () -> servicio.actualizarPerfil(actorCliente,
                        new ActualizarPerfilRequest("Nuevo", "Nombre", null, cliente.version())));
        assertNotNull(servicio.consultarPorId(admin, cliente.id()));
    }

    @Test
    void versionesObligatoriasYEdicionesConVersionAntiguaNoSobrescribenDatos() {
        UsuarioResponse cliente = crear(NombreRol.CLIENTE, "version@ejemplo.test", null);
        IdentidadAutenticada actorCliente = new IdentidadAutenticada(cliente.id());
        UsuarioResponse actualizado = servicio.actualizarPerfil(actorCliente,
                new ActualizarPerfilRequest("Primera", "Version", null, cliente.version()));
        assertError(CodigoError.VERSION_DESACTUALIZADA,
                () -> servicio.actualizarPerfil(actorCliente,
                        new ActualizarPerfilRequest("Segunda", "Version", null, cliente.version())));
        assertError(CodigoError.VERSION_DESACTUALIZADA,
                () -> servicio.cambiarRol(admin, cliente.id(),
                        new CambiarRolRequest(NombreRol.ADMINISTRADOR, cliente.version())));
        assertError(CodigoError.DATOS_INVALIDOS,
                () -> servicio.cambiarRol(admin, cliente.id(),
                        new CambiarRolRequest(NombreRol.ADMINISTRADOR, null)));

        UsuarioResponse suspendido = servicio.cambiarEstado(admin, cliente.id(),
                new CambiarEstadoCuentaRequest(EstadoCuenta.SUSPENDIDA, cliente.versionCuenta()));
        assertError(CodigoError.VERSION_DESACTUALIZADA,
                () -> servicio.cambiarEstado(admin, cliente.id(),
                        new CambiarEstadoCuentaRequest(EstadoCuenta.ACTIVA, cliente.versionCuenta())));
        assertEquals("Primera", servicio.consultarPorId(admin, cliente.id()).nombre());
        assertEquals(NombreRol.CLIENTE, servicio.consultarPorId(admin, cliente.id()).rol());
        assertEquals(EstadoCuenta.SUSPENDIDA, servicio.consultarPorId(admin, cliente.id()).estado());
        assertTrue(actualizado.version() > cliente.version());
        assertTrue(suspendido.versionCuenta() > cliente.versionCuenta());
    }

    private CrearUsuarioRequest solicitud(NombreRol rol, String correo, String cedula) {
        return new CrearUsuarioRequest("Ana", "Paz", cedula, correo, UUID.randomUUID().toString(), rol);
    }

    private UsuarioResponse crear(NombreRol rol, String correo, String cedula) {
        return servicio.crearUsuario(admin, solicitud(rol, correo, cedula));
    }

    private void assertError(CodigoError codigo, org.junit.jupiter.api.function.Executable accion) {
        assertEquals(codigo, assertThrows(ReglaNegocioException.class, accion).getError().codigo());
    }
}
