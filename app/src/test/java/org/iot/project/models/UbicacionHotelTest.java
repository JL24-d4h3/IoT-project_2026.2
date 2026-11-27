package org.iot.project.models;

import org.junit.Test;

import static org.junit.Assert.*;

public class UbicacionHotelTest {
    @Test public void rechazaPuntosInexistentesYFueraDelPlaneta() {
        double[][] invalidos = {{0d, 0d}, {-0d, 0d}, {Double.NaN, -77d}, {-12d, Double.POSITIVE_INFINITY},
                {-90.0001d, 10d}, {90.0001d, 10d}, {10d, -180.0001d}, {10d, 180.0001d}};
        for (double[] punto : invalidos) {
            assertFalse(UbicacionHotel.coordenadasValidas(punto[0], punto[1]));
            assertThrows(IllegalArgumentException.class,
                    () -> new UbicacionHotel(punto[0], punto[1], "", "", ""));
        }
    }

    @Test public void admiteEcuadorMeridianoYLimitesGeograficosConUbicacionReal() {
        for (double[] punto : new double[][]{{0d, -77d}, {-12d, 0d}, {-90d, -180d}, {90d, 180d}}) {
            assertTrue(UbicacionHotel.coordenadasValidas(punto[0], punto[1]));
        }
    }

    @Test public void conservaDatosOpcionalesSinInventarDireccionODistrito() {
        UbicacionHotel punto = new UbicacionHotel(-12.1d, -77.2d, null, " Lima ", null);
        assertEquals("", punto.direccion);
        assertEquals("Lima", punto.ciudad);
        assertEquals("", punto.distrito);
        assertEquals("Lima", punto.etiqueta());
    }

    @Test public void etiquetaPrefiereDireccionYNoRepiteLaCiudad() {
        assertEquals("Av. Arequipa 123, Lima", new UbicacionHotel(-12d, -77d,
                " Av. Arequipa 123, Lima ", "Lima", "Lima").etiqueta());
        assertEquals("Lima", new UbicacionHotel(-12d, -77d, "", "Lima", "LIMA").etiqueta());
        assertEquals("Miraflores, Lima", new UbicacionHotel(-12d, -77d, "", "Lima", "Miraflores").etiqueta());
    }

    @Test public void sinDatosTextualesLaEtiquetaIdentificaElPuntoElegido() {
        assertEquals("-12.100000, -77.200000", new UbicacionHotel(-12.1d, -77.2d, null, null, null).etiqueta());
    }
}
