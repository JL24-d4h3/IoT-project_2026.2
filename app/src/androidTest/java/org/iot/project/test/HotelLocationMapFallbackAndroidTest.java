package org.iot.project.test;

import android.content.Context;
import android.os.Bundle;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.iot.project.R;
import org.iot.project.models.Hotel;
import org.iot.project.ui.components.HotelLocationMapView;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Estados sin conexión al SDK: se ejecutan también cuando el build sí tiene clave local. */
@RunWith(AndroidJUnit4.class)
public class HotelLocationMapFallbackAndroidTest {
    @Test public void sinClaveAdmiteDatosTardiosYTodoElCicloSinInicializarGoogleMaps() {
        principal(() -> {
            HotelLocationMapView mapa = sinClave();
            mapa.onCreate(null);
            mapa.onStart(); mapa.onResume();
            mapa.mostrarHotel(hotel("h1", "Hotel Lima", -12.121, -77.03));
            assertEquals(1, mapa.getChildCount());
            assertEquals(mapa.getContext().getString(R.string.hotel_mapa_sin_configurar), aviso(mapa));
            assertTrue(mapa.getContentDescription().toString().contains("Hotel Lima"));
            mapa.onSaveInstanceState(new Bundle());
            mapa.onPause(); mapa.onStop(); mapa.onLowMemory();
            mapa.onDestroy(); mapa.onDestroy();
        });
    }

    @Test public void coordenadasInvalidasNoMuestranUnPuntoInventadoNiLaUbicacionPrevia() {
        principal(() -> {
            HotelLocationMapView mapa = sinClave();
            mapa.onCreate(null);
            mapa.mostrarHotel(hotel("h1", "Hotel Lima", -12.12, -77.03));
            for (double[] punto : new double[][]{{0, 0}, {Double.NaN, -77}, {-12, Double.POSITIVE_INFINITY},
                    {91, -77}, {-12, 181}}) {
                mapa.mostrarHotel(hotel("invalido", "Inválido", punto[0], punto[1]));
                assertEquals(mapa.getContext().getString(R.string.hotel_mapa_sin_ubicacion), aviso(mapa));
                assertFalse(mapa.getContentDescription().toString().contains("Hotel Lima"));
                assertEquals(1, mapa.getChildCount());
            }
            mapa.mostrarHotel(null);
            assertEquals(mapa.getContext().getString(R.string.hotel_mapa_sin_ubicacion), aviso(mapa));
            mapa.onDestroy();
        });
    }

    @Test public void limpiarYDestruirImpidenQueUnaRespuestaTardiaReabraElMapa() {
        principal(() -> {
            HotelLocationMapView mapa = sinClave();
            mapa.onCreate(null); mapa.onStart(); mapa.onResume();
            mapa.mostrarHotel(hotel("h1", "Primero", -12.12, -77.03));
            mapa.limpiar();
            assertEquals(mapa.getContext().getString(R.string.hotel_mapa_sin_ubicacion), aviso(mapa));
            mapa.onDestroy();
            mapa.mostrarHotel(hotel("h2", "Respuesta tardía", -13.52, -71.96));
            mapa.onStart(); mapa.onResume(); mapa.onSaveInstanceState(new Bundle()); mapa.onLowMemory();
            assertEquals(1, mapa.getChildCount());
            assertFalse(mapa.getContentDescription().toString().contains("Respuesta tardía"));
        });
    }

    private static HotelLocationMapView sinClave() {
        Context contexto = InstrumentationRegistry.getInstrumentation().getTargetContext();
        return new HotelLocationMapView(contexto) {
            @Override protected boolean tieneClaveConfigurada() { return false; }
        };
    }
    private static Hotel hotel(String id, String nombre, double latitud, double longitud) {
        Hotel hotel = new Hotel(id, nombre, "Miraflores", "Lima");
        hotel.setDireccion("Av. Prueba 123"); hotel.setUbicacion(latitud, longitud);
        return hotel;
    }
    private static String aviso(HotelLocationMapView mapa) { return ((TextView) mapa.getChildAt(0)).getText().toString(); }
    private static void principal(Runnable accion) { InstrumentationRegistry.getInstrumentation().runOnMainSync(accion); }
}
