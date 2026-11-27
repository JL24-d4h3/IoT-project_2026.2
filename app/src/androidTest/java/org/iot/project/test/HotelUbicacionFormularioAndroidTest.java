package org.iot.project.test;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.iot.project.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class HotelUbicacionFormularioAndroidTest {
    @Test public void ubicacionSoloSeEligeEnMapaYLosTextosSePuedenRevisar() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context contexto = new ContextThemeWrapper(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.Theme_Project);
            View formulario = LayoutInflater.from(contexto).inflate(R.layout.sheet_hotel, new FrameLayout(contexto), false);
            for (int id : new int[]{R.id.hotel_latitud, R.id.hotel_longitud}) {
                EditText coordenada = formulario.findViewById(id);
                assertFalse(coordenada.isFocusable());
                assertFalse(coordenada.isCursorVisible());
            }
            assertNotNull(formulario.findViewById(R.id.hotel_ubicacion_mapa));
            for (int id : new int[]{R.id.hotel_ciudad, R.id.hotel_distrito, R.id.hotel_direccion}) {
                EditText texto = formulario.findViewById(id);
                assertTrue(texto.isFocusable());
                texto.setText("Revisión manual");
                assertEquals("Revisión manual", texto.getText().toString());
            }
        });
    }
}
