package org.iot.project.data.firebase;

import org.junit.Test;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import static org.junit.Assert.*;

public class HotelUbicacionFirestoreTest {
    @Test public void localidadDireccionYCoordenadasSeActualizanJuntasSinCambiarPermisos() {
        Map<String, Object> datos = HotelFirebase.actualizacionDatos(" Hotel ", " Descripción ",
                " Calle Nueva 20 ", " Cusco ", " Centro ", -13.516731234, -71.978001234);
        assertEquals(new HashSet<>(Arrays.asList("nombre", "descripcion", "direccion", "ciudad", "distrito",
                "latitud", "longitud")), datos.keySet());
        assertEquals("Cusco", datos.get("ciudad"));
        assertEquals("Centro", datos.get("distrito"));
        assertEquals("Calle Nueva 20", datos.get("direccion"));
        assertFalse(datos.containsKey("administradorId"));
        assertFalse(datos.containsKey("publicado"));
    }

    @Test public void conservaPrecisionDelPuntoSeleccionado() {
        double latitud = -12.046435671234;
        double longitud = -77.042812345678;
        Map<String, Object> datos = HotelFirebase.actualizacionDatos("Hotel", "", "Av. Central 20",
                "Lima", "Centro", latitud, longitud);
        assertEquals(latitud, (double) datos.get("latitud"), 0d);
        assertEquals(longitud, (double) datos.get("longitud"), 0d);
    }

    @Test public void llamadaAnteriorConservaLaLocalidadSinSobrescribirla() {
        Map<String, Object> datos = HotelFirebase.actualizacionDatos("Hotel", "", "Av. Central 20", -12, -77);
        assertFalse(datos.containsKey("ciudad"));
        assertFalse(datos.containsKey("distrito"));
    }

    @Test public void requiereLocalidadYUnPuntoGeograficoReal() {
        assertThrows(IllegalArgumentException.class, () -> HotelFirebase.actualizacionDatos("Hotel", "", "Calle 20",
                " ", "Centro", -12, -77));
        assertThrows(IllegalArgumentException.class, () -> HotelFirebase.actualizacionDatos("Hotel", "", "Calle 20",
                "Lima", " ", -12, -77));
        for (double[] punto : new double[][]{{0, 0}, {Double.NaN, -77}, {-12, Double.POSITIVE_INFINITY}, {91, -77}}) {
            assertThrows(IllegalArgumentException.class, () -> HotelFirebase.actualizacionDatos("Hotel", "", "Calle 20",
                    "Lima", "Centro", punto[0], punto[1]));
        }
    }
}
