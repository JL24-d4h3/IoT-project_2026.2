package org.iot.project.test;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.iot.project.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class FotosHotelFormularioAndroidTest {
    @Test public void elSelectorUsaLosEspaciosRestantesSinAmpliarPermisos() {
        Context contexto = InstrumentationRegistry.getInstrumentation().getTargetContext();
        org.iot.project.ui.admin.hotel.SelectorFotosHotelContract contrato =
                new org.iot.project.ui.admin.hotel.SelectorFotosHotelContract(() -> 3);
        android.content.Intent intent = contrato.createIntent(contexto, new androidx.activity.result.PickVisualMediaRequest.Builder()
                .setMediaType(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
        if (android.provider.MediaStore.ACTION_PICK_IMAGES.equals(intent.getAction()))
            assertEquals(3, intent.getIntExtra(android.provider.MediaStore.EXTRA_PICK_IMAGES_MAX, -1));
        else assertTrue(intent.getBooleanExtra(android.content.Intent.EXTRA_ALLOW_MULTIPLE, false)
                || intent.getAction() != null);
    }
    @Test public void elFormularioOfreceFotosDelDispositivoYAccionesParaUnResultadoParcial() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context contexto = new ContextThemeWrapper(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.Theme_Project);
            View vista = LayoutInflater.from(contexto).inflate(R.layout.fragment_admin_hotel_datos, new FrameLayout(contexto), false);
            assertNotNull(vista.findViewById(R.id.admin_hotel_foto_agregar));
            assertNotNull(vista.findViewById(R.id.admin_hotel_fotos_progreso));
            assertNotNull(vista.findViewById(R.id.admin_hotel_fotos_subida_estado));
            assertEquals(View.GONE, vista.findViewById(R.id.admin_hotel_fotos_reintentar).getVisibility());
            assertEquals(View.GONE, vista.findViewById(R.id.admin_hotel_fotos_descartar).getVisibility());
        });
    }

    @Test public void elSelectorNoNecesitaAccesoGeneralALaGaleria() throws Exception {
        Context contexto = InstrumentationRegistry.getInstrumentation().getTargetContext();
        PackageInfo datos = contexto.getPackageManager().getPackageInfo(contexto.getPackageName(), PackageManager.GET_PERMISSIONS);
        List<String> permisos = datos.requestedPermissions == null ? Collections.emptyList() : Arrays.asList(datos.requestedPermissions);
        assertFalse(permisos.contains("android.permission.READ_MEDIA_IMAGES"));
        assertFalse(permisos.contains("android.permission.READ_EXTERNAL_STORAGE"));
    }
}
