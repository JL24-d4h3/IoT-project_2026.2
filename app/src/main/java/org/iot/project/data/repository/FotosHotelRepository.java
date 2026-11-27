package org.iot.project.data.repository;

import android.net.Uri;
import org.iot.project.core.ResultCallback;
import org.iot.project.models.Hotel;

/** Sube una imagen y entrega el hotel confirmado tras asociar su URL. */
public interface FotosHotelRepository {
    void subir(String hotelId, String solicitudId, Uri imagen, ResultCallback<Hotel> callback);
}
