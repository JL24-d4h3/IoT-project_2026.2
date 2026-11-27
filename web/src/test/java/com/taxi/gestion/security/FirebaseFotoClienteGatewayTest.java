package com.taxi.gestion.security;

import com.taxi.gestion.exception.*;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class FirebaseFotoClienteGatewayTest {
    private static final String ID = "123e4567-e89b-12d3-a456-426614174000";
    private Map<String, Object> perfil() {
        var datos = new HashMap<String, Object>();
        datos.putAll(Map.of("rol", "CLIENTE", "activo", true, "registroCompleto", false, "solicitudRegistroFoto", ID,
                "nombres", "María José", "apellidos", "García López", "tipoDocumento", "DNI", "numeroDocumento", "12345678"));
        datos.putAll(Map.of("fechaNacimiento", "2000-01-02", "email", "cliente@example.test", "telefono", "+51 999-888-777", "direccion", "Av. Ejemplo 123"));
        return datos;
    }
    @Test void exigePerfilActivoClienteYMarcadorDeSuRegistro() {
        assertDoesNotThrow(() -> FirebaseFotoClienteGateway.comprobarCliente("cliente", ID, perfil()));
        for (var cambio : Map.<String, Object>of("rol", "ADMIN_HOTEL", "activo", false).entrySet()) {
            var datos = perfil(); datos.put(cambio.getKey(), cambio.getValue());
            assertThrows(AccesoNoAutorizadoException.class, () -> FirebaseFotoClienteGateway.comprobarCliente("cliente", ID, datos));
        }
        assertThrows(AccesoNoAutorizadoException.class, () -> FirebaseFotoClienteGateway.comprobarCliente("cliente", ID, null));
        assertThrows(ConflictoEstadoException.class, () -> FirebaseFotoClienteGateway.comprobarCliente("cliente", "otro", perfil()));
        var legacy = perfil(); legacy.remove("registroCompleto");
        assertThrows(ConflictoEstadoException.class, () -> FirebaseFotoClienteGateway.comprobarCliente("cliente", ID, legacy));
    }
    @Test void validaCamposObligatoriosAntesDeDarRegistroPorCompleto() {
        for (String campo : new String[]{"nombres", "apellidos", "tipoDocumento", "numeroDocumento", "fechaNacimiento", "email", "telefono", "direccion"}) {
            var datos = perfil(); datos.remove(campo);
            assertThrows(ReglaNegocioException.class, () -> FirebaseFotoClienteGateway.comprobarCliente("cliente", ID, datos), campo);
        }
        var largo = perfil(); largo.put("direccion", "x".repeat(301));
        assertThrows(ReglaNegocioException.class, () -> FirebaseFotoClienteGateway.comprobarCliente("cliente", ID, largo));
    }
    @Test void aceptaTresTiposDeDocumentoYRechazaTipoOFormatoInvalidos() {
        for (String tipo : new String[]{"PASAPORTE", "CARNET_EXTRANJERIA"}) {
            for (String numero : new String[]{"A12", "AB123456", "A".repeat(30)}) {
                var datos = perfil(); datos.put("tipoDocumento", tipo); datos.put("numeroDocumento", numero);
                assertDoesNotThrow(() -> FirebaseFotoClienteGateway.comprobarCliente("cliente", ID, datos));
            }
        }
        for (String valor : new String[]{"1234567", "AB123456", "123456789"}) {
            var datos = perfil(); datos.put("numeroDocumento", valor);
            assertThrows(ReglaNegocioException.class, () -> FirebaseFotoClienteGateway.comprobarCliente("cliente", ID, datos));
        }
        var datos = perfil(); datos.put("tipoDocumento", "OTRO");
        assertThrows(ReglaNegocioException.class, () -> FirebaseFotoClienteGateway.comprobarCliente("cliente", ID, datos));
    }
    @Test void validaNacimientoYContactoSinExigirMayoriaDeEdad() {
        var menor = perfil(); menor.put("fechaNacimiento", LocalDate.now().minusYears(10).toString());
        menor.put("telefono", "+51 999.888.777");
        assertDoesNotThrow(() -> FirebaseFotoClienteGateway.comprobarCliente("cliente", ID, menor));
        for (String fecha : new String[]{"2000-02-30", "1899-12-31", LocalDate.now().plusDays(1).toString()}) {
            var datos = perfil(); datos.put("fechaNacimiento", fecha);
            assertThrows(ReglaNegocioException.class, () -> FirebaseFotoClienteGateway.comprobarCliente("cliente", ID, datos));
        }
        for (var cambio : Map.of("email", "sin-correo", "telefono", "999").entrySet()) {
            var datos = perfil(); datos.put(cambio.getKey(), cambio.getValue());
            assertThrows(ReglaNegocioException.class, () -> FirebaseFotoClienteGateway.comprobarCliente("cliente", ID, datos));
        }
    }
}
