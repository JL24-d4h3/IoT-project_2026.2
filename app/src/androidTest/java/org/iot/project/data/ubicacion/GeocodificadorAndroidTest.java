package org.iot.project.data.ubicacion;

import android.location.Address;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.iot.project.models.UbicacionHotel;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.*;

/** Solo mapea Address de prueba; no realiza búsquedas, llamadas de red ni lecturas GPS. */
@RunWith(AndroidJUnit4.class)
public final class GeocodificadorAndroidTest {
    @Test public void devuelveDireccionCiudadYDistritoDelResultadoReal() {
        Address direccion = direccion(-12.1d, -77.2d);
        direccion.setAddressLine(0, "Av. Larco 123");
        direccion.setLocality("Lima");
        direccion.setSubLocality("Miraflores");
        UbicacionHotel punto = GeocodificadorAndroid.mapear(List.of(direccion)).get(0);
        assertEquals("Av. Larco 123", punto.direccion);
        assertEquals("Lima", punto.ciudad);
        assertEquals("Miraflores", punto.distrito);
    }

    @Test public void usaProvinciaORegionSoloSiElProveedorNoTieneLocalidad() {
        Address direccion = direccion(-12.1d, -77.2d);
        direccion.setSubAdminArea("Provincia de Lima");
        direccion.setAdminArea("Región Lima");
        UbicacionHotel punto = GeocodificadorAndroid.mapear(List.of(direccion)).get(0);
        assertEquals("Provincia de Lima", punto.ciudad);
        assertEquals("", punto.direccion);
        assertEquals("", punto.distrito);
        direccion.setSubAdminArea(null);
        assertEquals("Región Lima", GeocodificadorAndroid.mapear(List.of(direccion)).get(0).ciudad);
    }

    @Test public void omiteResultadosSinCoordenadasInvalidosYDuplicados() {
        Address valido = direccion(-12.1d, -77.2d);
        valido.setAddressLine(0, "Hotel Central");
        Address repetido = direccion(-12.1d, -77.2d);
        repetido.setAddressLine(0, "hotel central");
        Address sinLongitud = new Address(Locale.ROOT);
        sinLongitud.setLatitude(-12d);
        List<UbicacionHotel> resultados = GeocodificadorAndroid.mapear(Arrays.asList(
                null, new Address(Locale.ROOT), sinLongitud, direccion(Double.NaN, -77d),
                direccion(0d, 0d), valido, repetido));
        assertEquals(1, resultados.size());
        assertEquals("Hotel Central", resultados.get(0).etiqueta());
        assertThrows(UnsupportedOperationException.class, () -> resultados.clear());
    }

    @Test public void respuestasVaciasNoSeConviertenEnCoordenadasFicticias() {
        assertTrue(GeocodificadorAndroid.mapear(null).isEmpty());
        assertTrue(GeocodificadorAndroid.mapear(List.of()).isEmpty());
    }

    private static Address direccion(double latitud, double longitud) {
        Address direccion = new Address(Locale.forLanguageTag("es-PE"));
        direccion.setLatitude(latitud);
        direccion.setLongitude(longitud);
        return direccion;
    }
}
