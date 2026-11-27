package org.iot.project.data.firebase;

import org.iot.project.models.Role;
import org.iot.project.models.User;
import org.junit.Test;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import static org.junit.Assert.*;

public class RegistroClientePerfilTest {
    private User cliente() {
        User user = new User("", " Ana ", " Pérez ", Role.SUPERADMIN);
        user.withDocumento("DNI", "12345678").withNacimiento("2000-01-02").withFoto("https://evil.test/no-confirmada.jpg");
        user.setEmail("ana@example.test"); user.setTelefono("+51 999 888 777"); user.setDireccion(" Calle Lima 123 ");
        return user;
    }
    @Test public void altaPersisteTodosLosDatosYEsClientePendienteSinFotoConfiada() {
        String solicitud = UUID.randomUUID().toString();
        Map<String, Object> datos = PerfilFirebase.nuevoClienteRegistro(cliente(), "ana@example.test", solicitud);
        assertEquals("Ana", datos.get("nombres")); assertEquals("Pérez", datos.get("apellidos"));
        assertEquals("DNI", datos.get("tipoDocumento")); assertEquals("12345678", datos.get("numeroDocumento"));
        assertEquals("2000-01-02", datos.get("fechaNacimiento")); assertEquals("ana@example.test", datos.get("email"));
        assertEquals("+51 999 888 777", datos.get("telefono")); assertEquals("Calle Lima 123", datos.get("direccion"));
        assertEquals("", datos.get("fotoUrl")); assertEquals(false, datos.get("registroCompleto"));
        assertEquals(solicitud, datos.get("solicitudRegistroFoto")); assertEquals("CLIENTE", datos.get("rol"));
        assertEquals(true, datos.get("activo")); assertFalse(datos.containsKey("password"));
    }
    @Test public void perfilPendienteNoEntregaUnaCuentaDeAcceso() {
        Map<String, Object> datos = PerfilFirebase.nuevoClienteRegistro(cliente(), "ana@example.test", UUID.randomUUID().toString());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> PerfilFirebase.cuenta("uid", "ana@example.test", datos))
                .getMessage().contains("pendiente"));
        datos.put("registroCompleto", true);
        assertEquals(Role.CLIENTE, PerfilFirebase.cuenta("uid", "ana@example.test", datos).getRol());
    }
    @Test public void perfilesAnterioresSinMarcadorYAdministradoresSiguenFuncionando() {
        for (Role rol : new Role[]{Role.CLIENTE, Role.ADMIN_HOTEL, Role.SUPERADMIN}) {
            Map<String, Object> datos = new HashMap<>(); datos.put("rol", rol.name()); datos.put("activo", true);
            datos.put("nombres", "Ana"); datos.put("apellidos", "Pérez");
            assertEquals(rol, PerfilFirebase.cuenta("uid", "ana@example.test", datos).getRol());
        }
    }
    @Test public void unRegistroIncompletoNoSeSerializa() {
        User usuario = cliente(); usuario.withDocumento("DNI", "");
        assertThrows(IllegalArgumentException.class, () -> PerfilFirebase.nuevoClienteRegistro(usuario, "ana@example.test", UUID.randomUUID().toString()));
        assertThrows(IllegalArgumentException.class, () -> PerfilFirebase.nuevoClienteRegistro(cliente(), "ana@example.test", "uuid-invalido"));
    }
}
