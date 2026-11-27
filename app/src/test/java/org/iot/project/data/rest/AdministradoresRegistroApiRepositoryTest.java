package org.iot.project.data.rest;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import org.iot.project.models.NuevoAdministrador;
import org.iot.project.models.Role;
import org.iot.project.models.User;
import org.junit.Test;

import static org.junit.Assert.*;

/** La UI solo confirma el alta cuando la respuesta pertenece al envío y a sus datos. */
public class AdministradoresRegistroApiRepositoryTest {
    private static final String SOLICITUD = "11111111-2222-4333-8444-555555555555";
    private final NuevoAdministrador datos = new NuevoAdministrador("Elena", "García",
            "admin@example.com", "+51999123456", "Fixture-Pass-2026!", "Fixture-Pass-2026!");

    @Test public void confirmaIdentidadRolYDatosSinInventarQueLaCuentaEstaActiva() {
        User creado = AdministradoresRegistroApiRepository.confirmar(respuesta(), SOLICITUD, datos);
        assertEquals("adminhotel_11111111222243338444555555555555", creado.getId());
        assertEquals(Role.ADMIN_HOTEL, creado.getRol());
        assertEquals(datos.email, creado.getEmail());
        assertEquals(datos.nombres, creado.getNombres());
        assertEquals(datos.apellidos, creado.getApellidos());
        assertEquals(datos.telefono, creado.getTelefono());
        assertTrue(creado.isActivo());
        JsonObject inactiva = respuesta();
        inactiva.addProperty("activo", false);
        assertFalse(AdministradoresRegistroApiRepository.confirmar(inactiva, SOLICITUD, datos).isActivo());
    }

    @Test public void rechazaOtroUidRolCorreoNombreApellidoOTelefono() {
        String[][] cambios = {{"id", "otro-uid"}, {"rol", "CLIENTE"}, {"email", "otra@example.com"},
                {"nombres", "Otra"}, {"apellidos", "Otra"}, {"telefono", "+51999123457"}};
        for (String[] cambio : cambios) {
            JsonObject recibida = respuesta();
            recibida.addProperty(cambio[0], cambio[1]);
            assertThrows(IllegalArgumentException.class,
                    () -> AdministradoresRegistroApiRepository.confirmar(recibida, SOLICITUD, datos));
        }
    }

    @Test public void unEstadoActivoAusenteONoBooleanoNoConfirmaElAlta() {
        JsonObject ausente = respuesta();
        ausente.remove("activo");
        assertThrows(IllegalArgumentException.class,
                () -> AdministradoresRegistroApiRepository.confirmar(ausente, SOLICITUD, datos));
        JsonObject texto = respuesta();
        texto.addProperty("activo", "true");
        assertThrows(IllegalArgumentException.class,
                () -> AdministradoresRegistroApiRepository.confirmar(texto, SOLICITUD, datos));
        JsonObject nulo = respuesta();
        nulo.add("activo", JsonNull.INSTANCE);
        assertThrows(IllegalArgumentException.class,
                () -> AdministradoresRegistroApiRepository.confirmar(nulo, SOLICITUD, datos));
    }

    @Test public void datosTruncadosONumericosNoSeConviertenSilenciosamenteATexto() {
        JsonObject nombre = respuesta();
        nombre.addProperty("nombres", 123);
        assertThrows(IllegalArgumentException.class,
                () -> AdministradoresRegistroApiRepository.confirmar(nombre, SOLICITUD, datos));
        JsonObject uid = respuesta();
        uid.remove("id");
        assertThrows(IllegalArgumentException.class,
                () -> AdministradoresRegistroApiRepository.confirmar(uid, SOLICITUD, datos));
    }

    private JsonObject respuesta() {
        JsonObject respuesta = new JsonObject();
        respuesta.addProperty("id", "adminhotel_11111111222243338444555555555555");
        respuesta.addProperty("rol", "ADMIN_HOTEL");
        respuesta.addProperty("nombres", datos.nombres);
        respuesta.addProperty("apellidos", datos.apellidos);
        respuesta.addProperty("email", datos.email);
        respuesta.addProperty("telefono", datos.telefono);
        respuesta.addProperty("activo", true);
        return respuesta;
    }
}
