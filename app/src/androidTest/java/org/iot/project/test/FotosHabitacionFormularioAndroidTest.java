package org.iot.project.test;

import android.content.Context;
import android.content.Intent;
import android.provider.MediaStore;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.iot.project.R;
import org.iot.project.ui.admin.hotel.SelectorFotosHotelContract;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class FotosHabitacionFormularioAndroidTest {
    @Test public void formularioExplicaElPrimerGuardadoYOfreceGaleriaYReintentos() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context context = new ContextThemeWrapper(InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.Theme_Project);
            View vista = LayoutInflater.from(context).inflate(R.layout.sheet_habitacion, new FrameLayout(context), false);
            assertEquals(context.getString(R.string.habitacion_fotos_primero),
                    ((TextView) vista.findViewById(R.id.habitacion_fotos_resumen)).getText().toString());
            assertNotNull(vista.findViewById(R.id.habitacion_fotos_seleccionar));
            assertNotNull(vista.findViewById(R.id.habitacion_fotos_galeria));
            assertEquals(View.GONE, vista.findViewById(R.id.habitacion_fotos_reintentar).getVisibility());
            assertEquals(View.GONE, vista.findViewById(R.id.habitacion_fotos_descartar).getVisibility());
        });
    }
    @Test public void selectorSeAjustaALosEspaciosRestantesDeLaHabitacion() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SelectorFotosHotelContract selector = new SelectorFotosHotelContract(() -> 2);
        Intent intent = selector.createIntent(context, new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
        if (MediaStore.ACTION_PICK_IMAGES.equals(intent.getAction()))
            assertEquals(2, intent.getIntExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, -1));
        else assertNotNull(intent.getAction());
    }
}
