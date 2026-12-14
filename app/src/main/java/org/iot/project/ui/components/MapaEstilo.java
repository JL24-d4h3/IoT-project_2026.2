package org.iot.project.ui.components;

import android.content.Context;
import android.content.res.Configuration;

import androidx.annotation.NonNull;

import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.model.MapStyleOptions;

import org.iot.project.R;

/** Aplica el estilo nocturno de Sereno al mapa cuando el sistema está en modo oscuro. */
final class MapaEstilo {

    private MapaEstilo() {
    }

    static void aplicar(@NonNull GoogleMap mapa, @NonNull Context contexto) {
        boolean noche = (contexto.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (!noche) return;
        try {
            mapa.setMapStyle(MapStyleOptions.loadRawResourceStyle(
                    contexto, R.raw.map_style_night));
        } catch (RuntimeException ignorado) {
            // Un estilo inválido no debe impedir ver la ubicación.
        }
    }
}
