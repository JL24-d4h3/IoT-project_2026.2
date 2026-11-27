package org.iot.project.test;

import android.content.Context;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.viewpager2.widget.ViewPager2;
import org.iot.project.R;
import org.iot.project.models.Room;
import org.iot.project.ui.components.RoomCardView;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class HabitacionGaleriaAndroidTest {
    @Test public void elClientePuedeRecorrerLasCuatroFotosYSuContador() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            RoomCardView tarjeta = tarjeta();
            Room habitacion = new Room("r1", "h1", "Doble", 100);
            for (int i = 0; i < 4; i++) habitacion.addFoto(fotoLocal());
            tarjeta.bind(habitacion);
            ViewPager2 paginas = tarjeta.findViewById(R.id.gallery_pager);
            assertEquals(4, paginas.getAdapter().getItemCount());
            paginas.setCurrentItem(3, false);
            assertEquals(3, paginas.getCurrentItem());
            TextView contador = tarjeta.findViewById(R.id.gallery_counter);
            assertEquals(View.VISIBLE, contador.getVisibility());
            assertEquals(tarjeta.getContext().getString(R.string.galeria_contador, 4, 4), contador.getText().toString());
            assertEquals(tarjeta.getResources().getDimensionPixelSize(R.dimen.room_card_image_height),
                    tarjeta.findViewById(R.id.gallery_frame).getLayoutParams().height);
        });
    }

    @Test public void unaTarjetaRecicladaRestableceLaPaginaYAdmiteHabitacionesSinFotos() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            RoomCardView tarjeta = tarjeta();
            tarjeta.bind(new Room("r1", "h1", "Doble", 100).addFoto(fotoLocal()).addFoto(fotoLocal()));
            ViewPager2 paginas = tarjeta.findViewById(R.id.gallery_pager);
            paginas.setCurrentItem(1, false);
            tarjeta.bind(new Room("r2", "h1", "Simple", 90).addFoto(fotoLocal()));
            assertEquals(0, paginas.getCurrentItem());
            assertEquals(1, paginas.getAdapter().getItemCount());
            assertEquals(View.GONE, tarjeta.findViewById(R.id.gallery_counter).getVisibility());
            tarjeta.bind(new Room("r3", "h1", "Simple", 80));
            assertEquals(1, paginas.getAdapter().getItemCount());
            assertEquals(View.GONE, tarjeta.findViewById(R.id.gallery_dots).getVisibility());
        });
    }

    private static RoomCardView tarjeta() {
        Context contexto = new ContextThemeWrapper(
                InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.Theme_Project);
        return new RoomCardView(contexto);
    }
    private static String fotoLocal() { return "android.resource://org.iot.project/" + R.drawable.ic_search_off; }
}
