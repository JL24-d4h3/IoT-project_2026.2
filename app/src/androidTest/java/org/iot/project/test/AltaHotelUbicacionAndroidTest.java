package org.iot.project.test;

import static org.junit.Assert.*;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.textfield.TextInputEditText;

import org.iot.project.R;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AltaHotelUbicacionAndroidTest {
    @Test public void formularioUsaElMapaYNoPermiteEscribirCoordenadas() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context contexto = new ContextThemeWrapper(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.Theme_Project);
            View formulario = LayoutInflater.from(contexto).inflate(
                    R.layout.fragment_superadmin_alta_hotel, new FrameLayout(contexto), false);
            assertNotNull(formulario.findViewById(R.id.sa_alta_mapa));
            for (int id : new int[]{R.id.sa_alta_latitud, R.id.sa_alta_longitud}) {
                TextInputEditText coordenada = formulario.findViewById(id);
                assertFalse(coordenada.isFocusable());
                assertFalse(coordenada.isSaveEnabled());
                assertEquals(0, coordenada.length());
            }
            TextInputEditText direccion = formulario.findViewById(R.id.sa_alta_direccion);
            assertTrue(direccion.isFocusable());
        });
    }
}
