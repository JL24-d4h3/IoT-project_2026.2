package org.iot.project.test;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.model.CameraPosition;
import com.google.android.gms.maps.model.LatLng;

import org.iot.project.R;
import org.iot.project.models.Hotel;
import org.iot.project.ui.components.HotelLocationMapView;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Orden de la ficha y cámara real del SDK, sin consultar hoteles ni usar GPS. */
@RunWith(AndroidJUnit4.class)
public final class HotelMapaClienteAndroidTest {
    @Test public void laUbicacionApareceAntesDeQueHayCerca() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context contexto = new ContextThemeWrapper(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.Theme_Project);
            View ficha = LayoutInflater.from(contexto).inflate(
                    R.layout.fragment_hotel_detail, new FrameLayout(contexto), false);
            View ubicacion = ficha.findViewById(R.id.detalle_mapa_seccion);
            View cercanos = ficha.findViewById(R.id.detalle_cerca_seccion);
            assertNotNull(ubicacion);
            assertNotNull(cercanos);
            assertSame(ubicacion.getParent(), cercanos.getParent());
            ViewGroup secciones = (ViewGroup) ubicacion.getParent();
            assertTrue(secciones.indexOfChild(ubicacion) < secciones.indexOfChild(cercanos));
            assertNotNull(encontrar(ubicacion, HotelLocationMapView.class));
        });
    }

    @Test public void elMapaRealCentraElHotelSinActivarLaUbicacionDelCliente() throws Exception {
        FirebaseEmulatorApplication.exigirProyectoDemo();
        Context contexto = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ApplicationInfo info = contexto.getPackageManager().getApplicationInfo(
                contexto.getPackageName(), PackageManager.GET_META_DATA);
        String clave = info.metaData == null ? null : info.metaData.getString("com.google.android.geo.API_KEY");
        assumeTrue("La comprobación del SDK necesita la clave local de Maps",
                clave != null && !clave.isBlank() && !clave.contains("${") && !clave.contains("REEMPLAZA"));

        AtomicReference<HotelLocationMapView> vista = new AtomicReference<>();
        AtomicReference<GoogleMap> sdk = new AtomicReference<>();
        AtomicReference<Throwable> fallo = new AtomicReference<>();
        AtomicBoolean centrado = new AtomicBoolean(false);
        CountDownLatch terminado = new CountDownLatch(1);
        Handler principal = new Handler(Looper.getMainLooper());
        long limite = SystemClock.uptimeMillis() + 10_000;
        Hotel hotel = new Hotel("hotel-mapa-local", "Hotel de prueba del mapa", "Miraflores", "Lima");
        hotel.setDireccion("Avenida de prueba 123");
        hotel.setUbicacion(-12.12, -77.03);

        try (ActivityScenario<UbicacionPruebaActivity> escenario = ActivityScenario.launch(UbicacionPruebaActivity.class)) {
            try {
                escenario.onActivity(host -> {
                    HotelLocationMapView mapa = new HotelLocationMapView(host);
                    vista.set(mapa);
                    host.setContentView(mapa);
                    mapa.mostrarHotel(hotel);
                    mapa.onCreate(null);
                    mapa.onStart();
                    mapa.onResume();
                    MapView nativo = encontrar(mapa, MapView.class);
                    assertNotNull("El mapa del hotel debe usar el SDK de Maps", nativo);
                    nativo.getMapAsync(googleMap -> {
                        sdk.set(googleMap);
                        Runnable comprobar = new Runnable() {
                            @Override public void run() {
                                try {
                                    LatLng punto = googleMap.getCameraPosition().target;
                                    if (Math.abs(punto.latitude - hotel.getLatitud()) < 0.00001
                                            && Math.abs(punto.longitude - hotel.getLongitud()) < 0.00001) {
                                        assertFalse(googleMap.isMyLocationEnabled());
                                        assertFalse(googleMap.getUiSettings().isMyLocationButtonEnabled());
                                        centrado.set(true);
                                        terminado.countDown();
                                    } else if (SystemClock.uptimeMillis() < limite) {
                                        principal.postDelayed(this, 50);
                                    } else terminado.countDown();
                                } catch (Throwable error) {
                                    fallo.set(error);
                                    terminado.countDown();
                                }
                            }
                        };
                        principal.post(comprobar);
                    });
                });
                assertTrue("El SDK debe entregar la cámara del hotel", terminado.await(11, TimeUnit.SECONDS));
                if (fallo.get() != null) throw new AssertionError("Falló la comprobación de la cámara", fallo.get());
                assertNotNull(sdk.get());
                assertTrue("La cámara debe apuntar a las coordenadas guardadas del hotel", centrado.get());
                escenario.onActivity(host -> {
                    GoogleMap mapa = sdk.get();
                    mapa.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(-12.121, -77.031), 14f));
                    assertCamara(mapa, -12.121, -77.031, 14f);
                    // Recargar opiniones y datos del mismo hotel respeta la exploración del cliente.
                    vista.get().mostrarHotel(hotel);
                    assertCamara(mapa, -12.121, -77.031, 14f);
                    // Una ubicación corregida sí debe encuadrar el punto nuevo.
                    hotel.setUbicacion(-12.13, -77.04);
                    vista.get().mostrarHotel(hotel);
                    assertCamara(mapa, -12.13, -77.04, 16f);
                });
            } finally {
                principal.removeCallbacksAndMessages(null);
                escenario.onActivity(host -> {
                    HotelLocationMapView mapa = vista.get();
                    if (mapa != null) {
                        mapa.onPause();
                        mapa.onStop();
                        mapa.onDestroy();
                    }
                });
            }
        }
    }

    private static void assertCamara(GoogleMap mapa, double latitud, double longitud, float zoom) {
        CameraPosition posicion = mapa.getCameraPosition();
        assertEquals(latitud, posicion.target.latitude, 0.00001);
        assertEquals(longitud, posicion.target.longitude, 0.00001);
        assertEquals(zoom, posicion.zoom, 0.01f);
    }

    private static <T extends View> T encontrar(View vista, Class<T> clase) {
        if (clase.isInstance(vista)) return clase.cast(vista);
        if (vista instanceof ViewGroup) {
            ViewGroup grupo = (ViewGroup) vista;
            for (int i = 0; i < grupo.getChildCount(); i++) {
                T resultado = encontrar(grupo.getChildAt(i), clase);
                if (resultado != null) return resultado;
            }
        }
        return null;
    }
}
