package org.iot.project.data.rest;

import com.google.gson.JsonObject;
import org.iot.project.data.firebase.HotelFirebase;

/** Verifica el destino exacto antes de aceptar una confirmación de subida. */
public final class FotosHabitacionJson {
    private FotosHabitacionJson() { }
    public static String confirmar(JsonObject respuesta, String hotelId, String habitacionId, String solicitudId) {
        try {
            if (respuesta == null || !respuesta.has("habitacionId")
                    || !respuesta.get("habitacionId").isJsonPrimitive()
                    || !respuesta.get("habitacionId").getAsJsonPrimitive().isString()
                    || !habitacionId.equals(respuesta.get("habitacionId").getAsString())
                    || !respuesta.has("fotos") || !respuesta.get("fotos").isJsonArray()
                    || respuesta.getAsJsonArray("fotos").size() > HotelFirebase.MAX_FOTOS_HABITACION)
                throw new IllegalArgumentException();
            return FotosHotelJson.confirmar(respuesta, hotelId, solicitudId);
        } catch (RuntimeException invalida) {
            throw new IllegalArgumentException("El servidor no confirmó la foto en esta habitación. Actualiza sus datos antes de reintentar.");
        }
    }
}
