package org.iot.project.utils;

import org.junit.Test;
import static org.junit.Assert.*;

public class BusquedaTextoTest {
    @Test public void buscaSinTildesMayusculasNiEspaciosRepetidos() {
        assertTrue(BusquedaTexto.coincide("  JOSE\u00a0  nunez ", "José Núñez"));
        assertTrue(BusquedaTexto.coincide("LIMA centro", "Hotel del Centro", "Lima"));
    }

    @Test public void exigeTodasLasPalabrasEntreLosCampos() {
        assertTrue(BusquedaTexto.coincide("maria hotel", "María", "admin@hotel.example.com"));
        assertFalse(BusquedaTexto.coincide("maria aeropuerto", "María", "Hotel Central"));
    }

    @Test public void consultaVaciaNoOcultaRegistrosSinDatosOpcionales() {
        assertTrue(BusquedaTexto.coincide("  ", (String[]) null));
        assertTrue(BusquedaTexto.coincide(null, (String) null));
        assertFalse(BusquedaTexto.coincide("taxi", (String) null));
    }
}
