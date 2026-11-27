package org.iot.project.test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewParent;
import android.widget.FrameLayout;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.iot.project.R;
import org.iot.project.utils.BusquedaTexto;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Regresión del runtime Android y de los formularios; no abre actividades ni consulta repositorios. */
@RunWith(AndroidJUnit4.class)
public final class SuperadminBuscadoresAndroidTest {
    @Test public void normalizaAcentosYSeparadoresUnicodeEnAndroid() {
        assertEquals("jose nunez lima", BusquedaTexto.normalizar("\t JOSÉ\u00a0NÚÑEZ\u0085\u2003LIMA \n"));
    }

    @Test public void consultaVariasPalabrasEntreCamposSinPerderElFiltroDeTexto() {
        assertTrue(BusquedaTexto.coincide(" JOSE\u00a0lima ", "José Núñez", "Hotel en Lima", null));
        assertFalse(BusquedaTexto.coincide("jose aeropuerto", "José Núñez", "Hotel en Lima", null));
    }

    @Test public void losTresBuscadoresSeInflanConSuTemaYAccionDeBorrar() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context contexto = new ContextThemeWrapper(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.Theme_Project);
            int[] layouts = {R.layout.fragment_superadmin_usuarios, R.layout.fragment_superadmin_hoteles,
                    R.layout.fragment_superadmin_conductores};
            int[] campos = {R.id.sa_usuarios_buscar, R.id.sa_hoteles_buscar, R.id.sa_conductores_buscar};
            for (int indice = 0; indice < layouts.length; indice++) {
                View vista = LayoutInflater.from(contexto).inflate(layouts[indice], new FrameLayout(contexto), false);
                TextInputEditText campo = vista.findViewById(campos[indice]);
                assertNotNull("Falta el buscador del formulario " + indice, campo);
                TextInputLayout contenedor = contenedorDe(campo);
                assertEquals(TextInputLayout.END_ICON_CLEAR_TEXT, contenedor.getEndIconMode());
                campo.setText("José Lima");
                assertEquals("José Lima", campo.getText().toString());
                campo.setText("");
                assertEquals(0, campo.length());
            }
        });
    }

    private static TextInputLayout contenedorDe(View campo) {
        ViewParent padre = campo.getParent();
        while (padre != null && !(padre instanceof TextInputLayout)) padre = padre.getParent();
        assertTrue("El buscador debe pertenecer a un TextInputLayout", padre instanceof TextInputLayout);
        return (TextInputLayout) padre;
    }
}
