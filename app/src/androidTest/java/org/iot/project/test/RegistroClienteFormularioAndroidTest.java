package org.iot.project.test;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;
import org.iot.project.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class RegistroClienteFormularioAndroidTest {
    @Test public void todosLosDatosDelClienteSePuedenCompletarSinIntroducirUrls() {
        principal(() -> {
            View vista = formulario();
            for (int id : new int[]{R.id.registro_nombres, R.id.registro_apellidos, R.id.registro_tipo_documento,
                    R.id.registro_numero_documento, R.id.registro_nacimiento, R.id.registro_correo,
                    R.id.registro_telefono, R.id.registro_domicilio, R.id.registro_foto_seleccionar})
                assertNotNull(vista.findViewById(id));
            MaterialAutoCompleteTextView selector = vista.findViewById(R.id.registro_tipo_documento);
            selector.setSimpleItems(R.array.registro_tipos_documento);
            assertEquals(3, selector.getAdapter().getCount());
            assertEquals("DNI", selector.getAdapter().getItem(0));
            assertEquals("Pasaporte", selector.getAdapter().getItem(1));
            assertEquals("Carné de extranjería", selector.getAdapter().getItem(2));
            TextInputLayout telefono = vista.findViewById(R.id.registro_telefono_campo);
            assertEquals("Teléfono", telefono.getHint().toString());
            assertNotNull(vista.findViewById(R.id.registro_foto));
            assertEquals(View.GONE, vista.findViewById(R.id.registro_progreso).getVisibility());
        });
    }
    @Test public void nacimientoUsaSelectorYContrasenasNoSeRestauran() {
        principal(() -> {
            View vista = formulario();
            EditText nacimiento = vista.findViewById(R.id.registro_nacimiento);
            assertFalse(nacimiento.isFocusable()); assertTrue(nacimiento.isClickable());
            assertFalse(vista.findViewById(R.id.registro_contrasena).isSaveEnabled());
            assertFalse(vista.findViewById(R.id.registro_contrasena_repetir).isSaveEnabled());
        });
    }
    private static View formulario() {
        Context contexto = new ContextThemeWrapper(InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.Theme_Project);
        return LayoutInflater.from(contexto).inflate(R.layout.fragment_registro, new FrameLayout(contexto), false);
    }
    private static void principal(Runnable tarea) { InstrumentationRegistry.getInstrumentation().runOnMainSync(tarea); }
}
