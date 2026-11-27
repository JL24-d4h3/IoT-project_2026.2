package org.iot.project.test;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.iot.project.R;
import org.iot.project.ui.common.ubicacion.UbicacionHotelSheet;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Ciclo de vida real del selector sin búsquedas, sesión ni escrituras. */
@RunWith(AndroidJUnit4.class)
public final class SelectorUbicacionAndroidTest {
    @Test public void abrirSinPuntoNoPermiteConfirmarNiInventaCoordenadas() {
        FirebaseEmulatorApplication.exigirProyectoDemo();
        try (ActivityScenario<UbicacionPruebaActivity> escenario = ActivityScenario.launch(UbicacionPruebaActivity.class)) {
            escenario.onActivity(host -> {
                UbicacionHotelSheet hoja = UbicacionHotelSheet.nueva(Double.NaN, Double.NaN, "Lima");
                hoja.showNow(host.getSupportFragmentManager(), UbicacionHotelSheet.TAG);
                View contenido = hoja.requireView();
                assertFalse(contenido.findViewById(R.id.ubicacion_confirmar).isEnabled());
                assertEquals("", ((TextView) contenido.findViewById(R.id.ubicacion_coordenadas)).getText().toString());
                assertEquals("Lima", ((EditText) contenido.findViewById(R.id.ubicacion_consulta)).getText().toString());
                assertNull(host.getUltimoResultado());
                assertNotNull(hoja.requireDialog());
            });
        }
    }

    @Test public void recrearConservaPuntoYConsultaYDevuelveLaPrecisionOriginal() {
        FirebaseEmulatorApplication.exigirProyectoDemo();
        double latitud = -12.046435671;
        double longitud = -77.042812345;
        String consulta = "Avenida de prueba, Lima";
        try (ActivityScenario<UbicacionPruebaActivity> escenario = ActivityScenario.launch(UbicacionPruebaActivity.class)) {
            escenario.onActivity(host -> {
                UbicacionHotelSheet hoja = UbicacionHotelSheet.nueva(latitud, longitud, "Lima");
                hoja.showNow(host.getSupportFragmentManager(), UbicacionHotelSheet.TAG);
                ((EditText) hoja.requireView().findViewById(R.id.ubicacion_consulta)).setText(consulta);
                assertTrue(hoja.requireView().findViewById(R.id.ubicacion_confirmar).isEnabled());
            });
            escenario.recreate();
            escenario.onActivity(host -> {
                UbicacionHotelSheet hoja = (UbicacionHotelSheet) host.getSupportFragmentManager()
                        .findFragmentByTag(UbicacionHotelSheet.TAG);
                assertNotNull("El diálogo debe restaurarse al recrear la actividad", hoja);
                View contenido = hoja.requireView();
                assertEquals(consulta, ((EditText) contenido.findViewById(R.id.ubicacion_consulta)).getText().toString());
                View confirmar = contenido.findViewById(R.id.ubicacion_confirmar);
                assertTrue(confirmar.isEnabled());
                assertTrue(confirmar.performClick());
                Bundle resultado = host.getUltimoResultado();
                assertNotNull("Confirmar devuelve el punto mediante FragmentResult", resultado);
                assertEquals(latitud, resultado.getDouble(UbicacionHotelSheet.LATITUD), 0d);
                assertEquals(longitud, resultado.getDouble(UbicacionHotelSheet.LONGITUD), 0d);
                assertEquals("", resultado.getString(UbicacionHotelSheet.DIRECCION));
                assertEquals("", resultado.getString(UbicacionHotelSheet.CIUDAD));
                assertEquals("", resultado.getString(UbicacionHotelSheet.DISTRITO));
                host.getSupportFragmentManager().executePendingTransactions();
            });
        }
    }
}
