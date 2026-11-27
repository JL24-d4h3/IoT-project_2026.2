package org.iot.project.ui.superadmin.conductores;

import org.iot.project.models.Driver;
import org.iot.project.models.TaxistaAdministrado;
import org.iot.project.models.Vehicle;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class ConsultaConductoresTest {
    private final TaxistaAdministrado aprobado = conductor("7", "José", "Núñez", "jose@example.com", "945111222", "ABC-123", true);
    private final TaxistaAdministrado pendiente = conductor("9", "Ana", "López", "ana@example.com", "956333444", "XYZ-456", false);
    private final List<TaxistaAdministrado> todos = Arrays.asList(aprobado, pendiente);

    @Test public void buscaSinTildesNiMayusculas() {
        assertEquals(Arrays.asList(aprobado), ConsultaConductores.filtrar(todos, "JOSE NUNEZ", false));
        assertEquals(Arrays.asList(pendiente), ConsultaConductores.filtrar(todos, "  lOPEZ  ", false));
    }

    @Test public void combinaBusquedaYFiltroDePendientes() {
        assertTrue(ConsultaConductores.filtrar(todos, "Jose", true).isEmpty());
        assertEquals(Arrays.asList(pendiente), ConsultaConductores.filtrar(todos, "Ana", true));
    }

    @Test public void encuentraContactoPlacaEIdentificador() {
        for (String consulta : Arrays.asList("jose@example.com", "945111", "abc-123", "7")) {
            assertEquals(Arrays.asList(aprobado), ConsultaConductores.filtrar(todos, consulta, false));
        }
    }

    @Test public void limpiarBusquedaRecuperaListadoOrdenadoSinModificarOrigen() {
        assertTrue(ConsultaConductores.filtrar(todos, "inexistente", false).isEmpty());
        assertEquals(Arrays.asList(pendiente, aprobado), ConsultaConductores.filtrar(todos, "  ", false));
        assertEquals(Arrays.asList(aprobado, pendiente), todos);
    }

    @Test public void camposOpcionalesNoImpidenBuscarUnConductorSinVehiculo() {
        TaxistaAdministrado sinDatos = new TaxistaAdministrado(new Driver("11", "Luis", "Pérez"), false, true);
        assertEquals(Arrays.asList(sinDatos), ConsultaConductores.filtrar(Arrays.asList(sinDatos), "luis", true));
        assertTrue(ConsultaConductores.filtrar(Arrays.asList(sinDatos), "placa", false).isEmpty());
    }

    private static TaxistaAdministrado conductor(String id, String nombre, String apellido, String correo,
            String telefono, String placa, boolean habilitado) {
        return new TaxistaAdministrado(new Driver(id, nombre, apellido)
                .withContacto(correo, telefono, null).withVehiculo(new Vehicle(placa)), habilitado, true);
    }
}
