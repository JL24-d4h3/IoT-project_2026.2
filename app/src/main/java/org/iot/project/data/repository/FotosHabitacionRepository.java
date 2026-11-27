package org.iot.project.data.repository;

import android.net.Uri;
import org.iot.project.core.ResultCallback;
import org.iot.project.models.Room;

/** El servidor confirma tanto la subida como su asociación a una habitación existente. */
public interface FotosHabitacionRepository {
    void subir(String hotelId, String habitacionId, String solicitudId, Uri imagen, ResultCallback<Room> callback);
}
