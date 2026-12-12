package org.iot.project.data.repository;

import androidx.annotation.NonNull;

import org.iot.project.core.ResultCallback;

import java.util.Set;

/**
 * Hoteles marcados como favoritos por el cliente.
 *
 * <p>Se guardan por cuenta, no en memoria de pantalla: así el corazón no se
 * "olvida" al cambiar de pestaña ni al reabrir la aplicación.
 */
public interface FavoritosRepository {

    interface Suscripcion {
        void cancelar();
    }

    /** IDs de hotel marcados como favoritos, mientras la pantalla está visible. */
    @NonNull
    Suscripcion escuchar(@NonNull String usuarioId, @NonNull ResultCallback<Set<String>> callback);

    /** Marca o quita un hotel de favoritos. El listener de {@link #escuchar} ya avisa del cambio. */
    void alternar(@NonNull String usuarioId, @NonNull String hotelId, boolean marcar,
                 @NonNull ResultCallback<Boolean> callback);
}
