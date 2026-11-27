package org.iot.project.test;

import android.util.Log;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.iot.project.data.ubicacion.GeocodificadorAndroid;
import org.iot.project.data.ubicacion.GeocodificadorHotel;
import org.iot.project.models.UbicacionHotel;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

/** Consulta pública de demostración: también verifica la degradación cuando falta el servicio del dispositivo. */
@RunWith(AndroidJUnit4.class)
public final class UbicacionBusquedaAndroidTest {
    @Test public void elServicioRealRespondeConPuntosValidosOUnErrorControlado() throws Exception {
        FirebaseEmulatorApplication.exigirProyectoDemo();
        CountDownLatch terminado = new CountDownLatch(1);
        AtomicInteger llamadas = new AtomicInteger();
        AtomicReference<List<UbicacionHotel>> encontrados = new AtomicReference<>();
        AtomicReference<String> fallo = new AtomicReference<>();
        GeocodificadorAndroid servicio = new GeocodificadorAndroid(
                InstrumentationRegistry.getInstrumentation().getTargetContext());
        servicio.buscar("Miraflores, Lima, Perú", new GeocodificadorHotel.Respuesta() {
            @Override public void exito(List<UbicacionHotel> lugares) {
                llamadas.incrementAndGet(); encontrados.set(lugares); terminado.countDown();
            }
            @Override public void error(String mensaje) {
                llamadas.incrementAndGet(); fallo.set(mensaje); terminado.countDown();
            }
        });
        assertTrue("El proveedor debe terminar o vencer su timeout", terminado.await(16, TimeUnit.SECONDS));
        assertEquals(1, llamadas.get());
        if (encontrados.get() != null) {
            assertNull(fallo.get());
            assertFalse(encontrados.get().isEmpty());
            assertTrue(encontrados.get().size() <= 5);
            for (UbicacionHotel lugar : encontrados.get())
                assertTrue(UbicacionHotel.coordenadasValidas(lugar.latitud, lugar.longitud));
            Log.i("IotUbicacionTest", "BUSQUEDA_CIUDAD_OK resultados=" + encontrados.get().size());
        } else {
            assertNotNull(fallo.get());
            assertFalse(fallo.get().isBlank());
            Log.i("IotUbicacionTest", "BUSQUEDA_CIUDAD_NO_DISPONIBLE error_controlado=true");
        }
    }
}
