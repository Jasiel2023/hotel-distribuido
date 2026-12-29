package com.hotel.distribuido.usuario_servicio.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ModeloDominioTests {

    // Solo para pruebas de persistencia: cumple el formato, no representa una clave utilizable.
    private static final String HASH_DE_PRUEBA = "$2b$12$" + "a".repeat(53);

    @Test
    void normalizaCorreoYCedulaOpcional() {
        Usuario usuario = new Usuario(" Ana ", " Paz ", "  ", new Rol());
        Cuenta cuenta = new Cuenta("  Ana@EJEMPLO.COM  ", HASH_DE_PRUEBA, usuario);

        assertEquals("ana@ejemplo.com", cuenta.getCorreo());
        assertEquals("Ana", usuario.getNombre());
        assertNull(usuario.getCedula());
        assertEquals(usuario, cuenta.getUsuario());
        assertEquals(cuenta, usuario.getCuenta());
    }

    @Test
    void impideCamposObligatoriosVaciosYClavesSinHash() {
        Rol rol = new Rol();
        assertThrows(IllegalArgumentException.class, () -> new Usuario("  ", "Paz", null, rol));
        assertThrows(IllegalArgumentException.class, () -> new Usuario("Ana", "", null, rol));
        assertThrows(IllegalArgumentException.class, () -> new Usuario("Ana", "Paz", null, null));

        Usuario usuario = new Usuario("Ana", "Paz", null, rol);
        assertThrows(IllegalArgumentException.class, () -> new Cuenta("  ", HASH_DE_PRUEBA, usuario));
        assertThrows(IllegalArgumentException.class, () -> new Cuenta("ana@ejemplo.com", "sin-hash", usuario));
        assertThrows(IllegalArgumentException.class, () -> new Cuenta("ana@ejemplo.com", HASH_DE_PRUEBA, null));
        assertThrows(IllegalArgumentException.class, () -> usuario.cambiarRol(null));
    }

    @Test
    void usuarioNoPuedeTenerDosCuentas() {
        Usuario usuario = new Usuario("Ana", "Paz", null, new Rol());
        new Cuenta("ana@ejemplo.com", HASH_DE_PRUEBA, usuario);

        assertThrows(IllegalArgumentException.class,
                () -> new Cuenta("otro@ejemplo.com", HASH_DE_PRUEBA, usuario));
    }

    @Test
    void impidePersistirUsuarioSinCuenta() {
        Usuario usuario = new Usuario("Ana", "Paz", null, new Rol());

        assertThrows(IllegalStateException.class, usuario::antesDeCrear);
    }
}
