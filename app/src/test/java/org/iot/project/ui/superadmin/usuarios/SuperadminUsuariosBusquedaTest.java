package org.iot.project.ui.superadmin.usuarios;

import org.iot.project.models.Role;
import org.iot.project.models.User;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SuperadminUsuariosBusquedaTest {
    @Test public void combinaRolConNombreSinTildesYMayusculas() {
        User administrador = usuario("admin", "José", "Pérez", Role.ADMIN_HOTEL, "jose@example.com");
        User cliente = usuario("cliente", "José", "Pérez", Role.CLIENTE, "cliente@example.com");
        assertEquals(Collections.singletonList(administrador), SuperadminUsuariosViewModel.seleccionar(
                Arrays.asList(cliente, administrador), Role.ADMIN_HOTEL, " JOSE pérez "));
    }

    @Test public void buscaCorreoDocumentoIdYTelefonoSinOcultarInactivos() {
        User administrador = usuario("uid-unico", "Ana", "Díaz", Role.ADMIN_HOTEL, "ana@example.com");
        administrador.withDocumento("DNI", "87654321");
        administrador.setTelefono("5551234");
        administrador.setActivo(false);
        for (String consulta : Arrays.asList("ANA@EXAMPLE", "87654321", "UID-UNICO", "5551234")) {
            assertEquals(Collections.singletonList(administrador), SuperadminUsuariosViewModel.seleccionar(
                    Collections.singletonList(administrador), null, consulta));
        }
    }

    @Test public void consultaVaciaConservaOrdenYCambiarRolNoEnsachaBusqueda() {
        User cliente = usuario("1", "Ana", "Díaz", Role.CLIENTE, null);
        User conductor = usuario("2", "Luis", "Paz", Role.CONDUCTOR, null);
        List<User> cuentas = Arrays.asList(conductor, cliente);
        assertEquals(cuentas, SuperadminUsuariosViewModel.seleccionar(cuentas, null, " \t "));
        assertTrue(SuperadminUsuariosViewModel.seleccionar(cuentas, Role.CONDUCTOR, "ana").isEmpty());
    }

    @Test public void cadaPalabraDebeCoincidirYCorreoNuloNoHaceFallarLaLista() {
        User cuenta = usuario("3", "Ana", "Díaz", Role.ADMIN_HOTEL, null);
        assertEquals(Collections.singletonList(cuenta), SuperadminUsuariosViewModel.seleccionar(
                Collections.singletonList(cuenta), null, "diaz ana"));
        assertTrue(SuperadminUsuariosViewModel.seleccionar(
                Collections.singletonList(cuenta), null, "ana inexistente").isEmpty());
    }

    private static User usuario(String id, String nombre, String apellido, Role rol, String correo) {
        User cuenta = new User(id, nombre, apellido, rol);
        cuenta.setEmail(correo);
        return cuenta;
    }
}
