package org.iot.project.models;

import org.junit.Test;

import static org.junit.Assert.*;

public class NuevoAdministradorTest {
    private static final String PASSWORD = "Fixture-Pass-2026!";

    @Test public void normalizaDatosPersonalesSinModificarLaContrasena() {
        NuevoAdministrador datos = nuevo("  Elena  ", "  García  ", " ADMIN@EXAMPLE.COM ", " +51999123456 ", " " + PASSWORD);
        assertEquals("Elena", datos.nombres);
        assertEquals("García", datos.apellidos);
        assertEquals("admin@example.com", datos.email);
        assertEquals("+51999123456", datos.telefono);
        assertEquals(" " + PASSWORD, datos.getContrasena());
        assertEquals(datos.firma(), nuevo("Elena", "García", "admin@example.com", "+51999123456", " " + PASSWORD).firma());
    }

    @Test public void exigeDatosMinimosYConfirmacionAntesDeCrearUnaSolicitud() {
        assertThrows(IllegalArgumentException.class, () -> nuevo(" ", "García", "admin@example.com", "", PASSWORD));
        assertThrows(IllegalArgumentException.class, () -> nuevo("Elena", "", "admin@example.com", "", PASSWORD));
        assertThrows(IllegalArgumentException.class, () -> nuevo("Elena", "García", "sin-correo", "", PASSWORD));
        assertThrows(IllegalArgumentException.class, () -> nuevo("Elena", "García", "admin@example.com", "1".repeat(31), PASSWORD));
        assertThrows(IllegalArgumentException.class, () -> nuevo("Elena", "García", "admin@example.com", "", "corta"));
        assertThrows(IllegalArgumentException.class, () -> new NuevoAdministrador(
                "Elena", "García", "admin@example.com", "", PASSWORD, "Distinta-2026!"));
    }

    @Test public void cambiosEnContrasenaOTelefonoNoReutilizanLaFirmaDelRegistroAnterior() {
        NuevoAdministrador original = nuevo("Elena", "García", "admin@example.com", "+51999123456", PASSWORD);
        assertNotEquals(original.firma(), nuevo("Elena", "García", "admin@example.com", "+51999123457", PASSWORD).firma());
        assertNotEquals(original.firma(), nuevo("Elena", "García", "admin@example.com", "+51999123456", PASSWORD + "2").firma());
        assertFalse(original.firma().contains(PASSWORD));
    }

    @Test public void laFirmaDistingueCamposInclusoSiContienenElSeparadorNulo() {
        NuevoAdministrador primero = nuevo("Elena\0María", "García", "admin@example.com", "", PASSWORD);
        NuevoAdministrador segundo = nuevo("Elena", "María\0García", "admin@example.com", "", PASSWORD);
        assertNotEquals(primero.firma(), segundo.firma());
    }

    @Test public void rechazaContrasenaCompuestaSoloPorEspaciosComoElServidor() {
        assertThrows(IllegalArgumentException.class,
                () -> nuevo("Elena", "García", "admin@example.com", "", "        "));
    }

    private static NuevoAdministrador nuevo(String nombres, String apellidos, String email,
                                             String telefono, String password) {
        return new NuevoAdministrador(nombres, apellidos, email, telefono, password, password);
    }
}
