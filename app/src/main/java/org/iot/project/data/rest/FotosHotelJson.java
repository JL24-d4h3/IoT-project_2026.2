package org.iot.project.data.rest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.iot.project.data.firebase.HotelFirebase;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/** Confirma la asociación, no acepta una URL aislada como prueba de guardado. */
public final class FotosHotelJson {
    private FotosHotelJson() { }
    public static String confirmar(JsonObject respuesta, String hotelId, String solicitudId) {
        try {
            if (respuesta == null || !hotelId.equals(texto(respuesta, "hotelId"))
                    || !solicitudId.equals(texto(respuesta, "solicitudId"))
                    || !respuesta.has("fotos") || !respuesta.get("fotos").isJsonArray()) throw new IllegalArgumentException();
            String url = texto(respuesta, "url");
            URI uri = URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || !"res.cloudinary.com".equalsIgnoreCase(uri.getHost())
                    || uri.getUserInfo() != null || uri.getFragment() != null) throw new IllegalArgumentException();
            List<String> fotos = new ArrayList<>();
            for (JsonElement elemento : respuesta.getAsJsonArray("fotos")) {
                if (!elemento.isJsonPrimitive() || !elemento.getAsJsonPrimitive().isString()) throw new IllegalArgumentException();
                fotos.add(elemento.getAsString());
            }
            List<String> validas = HotelFirebase.fotosHotel(fotos);
            if (validas.isEmpty() || validas.size() != fotos.size() || !validas.contains(url)) throw new IllegalArgumentException();
            return url;
        } catch (RuntimeException invalida) {
            throw new IllegalArgumentException("El servidor no confirmó la fotografía en este hotel. Actualiza la galería antes de reintentar.");
        }
    }
    private static String texto(JsonObject objeto, String nombre) {
        JsonElement valor = objeto.get(nombre);
        return valor != null && valor.isJsonPrimitive() && valor.getAsJsonPrimitive().isString() ? valor.getAsString() : "";
    }
}
