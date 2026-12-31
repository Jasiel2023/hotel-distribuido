package com.hotel.distribuido.usuario_servicio;

import com.hotel.distribuido.usuario_servicio.model.Cuenta;
import com.hotel.distribuido.usuario_servicio.model.EstadoCuenta;
import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import com.hotel.distribuido.usuario_servicio.model.Rol;
import com.hotel.distribuido.usuario_servicio.model.Usuario;
import com.hotel.distribuido.usuario_servicio.repository.CuentaRepository;
import com.hotel.distribuido.usuario_servicio.repository.RolRepository;
import com.hotel.distribuido.usuario_servicio.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@Transactional
@EnabledIfEnvironmentVariable(named = "USUARIO_TEST_DATABASE_URL", matches = "jdbc:postgresql:.*")
class UsuarioPersistenciaTests {

    // Marcador de formato BCrypt, no un hash generado para una cuenta real.
    private static final String HASH_DE_PRUEBA = "$2b$12$" + "a".repeat(53);

    @DynamicPropertySource
    static void baseDeDatosDePrueba(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("USUARIO_TEST_DATABASE_URL"));
        properties.add("spring.datasource.username", () -> System.getenv("USUARIO_TEST_DATABASE_USERNAME"));
        properties.add("spring.datasource.password", () -> System.getenv("USUARIO_TEST_DATABASE_PASSWORD"));
    }

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private CuentaRepository cuentas;

    @Autowired
    private RolRepository roles;

    @Autowired
    private EntityManager entityManager;

    @Test
    void cargaUnicamenteLosTresRolesSinCuentasIniciales() {
        Set<NombreRol> nombres = roles.findAll().stream().map(Rol::getNombre).collect(Collectors.toSet());
        assertEquals(Set.copyOf(Arrays.asList(NombreRol.values())), nombres);
        assertEquals(3, roles.count());
    }

    @Test
    void persisteUsuarioCuentaYRolConFechasVersionYCorreoNormalizado() {
        Usuario usuario = nuevoUsuario("  ANA@EJEMPLO.COM ", "ID-" + UUID.randomUUID().toString().substring(0, 20));
        usuarios.saveAndFlush(usuario);
        UUID id = usuario.getId();
        entityManager.clear();

        Usuario guardado = usuarios.findById(id).orElseThrow();
        assertEquals(NombreRol.CLIENTE, guardado.getRol().getNombre());
        assertEquals("ana@ejemplo.com", guardado.getCuenta().getCorreo());
        assertEquals(EstadoCuenta.ACTIVA, guardado.getCuenta().getEstado());
        assertEquals(id, guardado.getCuenta().getUsuario().getId());
        assertTrue(cuentas.findByCorreo("ana@ejemplo.com").isPresent());
        assertNotNull(guardado.getCreadoEn());
        assertNotNull(guardado.getActualizadoEn());
        assertNotNull(guardado.getVersion());
        assertNotNull(guardado.getCuenta().getCreadoEn());
        assertNotNull(guardado.getCuenta().getVersion());
    }

    @Test
    void impideCorreosDuplicadosSinDistinguirMayusculas() {
        usuarios.saveAndFlush(nuevoUsuario("ANA@EJEMPLO.COM", null));

        assertThrows(DataIntegrityViolationException.class,
                () -> usuarios.saveAndFlush(nuevoUsuario("ana@ejemplo.com", null)));
    }

    @Test
    void permiteCedulasAusentesEImpideCedulasRepetidas() {
        usuarios.saveAndFlush(nuevoUsuario("primero@ejemplo.com", null));
        usuarios.saveAndFlush(nuevoUsuario("segundo@ejemplo.com", "  "));
        usuarios.saveAndFlush(nuevoUsuario("tercero@ejemplo.com", "CED-" + UUID.randomUUID().toString().substring(0, 20)));
        String cedula = "CED-COMPARTIDA-PRUEBA";
        usuarios.saveAndFlush(nuevoUsuario("cuarto@ejemplo.com", cedula));

        assertThrows(DataIntegrityViolationException.class,
                () -> usuarios.saveAndFlush(nuevoUsuario("quinto@ejemplo.com", cedula)));
    }

    private Usuario nuevoUsuario(String correo, String cedula) {
        Rol cliente = roles.findByNombre(NombreRol.CLIENTE).orElseThrow();
        Usuario usuario = new Usuario("Ana", "Paz", cedula, cliente);
        new Cuenta(correo, HASH_DE_PRUEBA, usuario);
        return usuario;
    }
}
