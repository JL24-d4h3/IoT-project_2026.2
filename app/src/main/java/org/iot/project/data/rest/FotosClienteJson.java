package org.iot.project.data.rest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.net.URI;

/** La respuesta debe confirmar el UID y la operación exactos del registro. */
public final class FotosClienteJson {
    private FotosClienteJson() { }
    public static String confirmar(JsonObject respuesta, String usuarioId, String solicitudId) {
        try {
            if (respuesta == null || !usuarioId.equals(texto(respuesta, "usuarioId"))
                    || !solicitudId.equals(texto(respuesta, "solicitudId"))) throw new IllegalArgumentException();
            String url = texto(respuesta, "url");
            URI uri = URI.create(url);
            if (url.length() > 4096 || !"https".equalsIgnoreCase(uri.getScheme())
                    || !"res.cloudinary.com".equalsIgnoreCase(uri.getHost()) || uri.getUserInfo() != null
                    || uri.getPort() != -1 || uri.getQuery() != null || uri.getFragment() != null
                    || uri.getPath() == null || !uri.getPath().contains("/image/upload/")) throw new IllegalArgumentException();
            return url;
        } catch (RuntimeException invalida) {
            throw new IllegalArgumentException("El servidor no confirmó la fotografía en tu perfil. Reintenta el registro.");
        }
    }
    private static String texto(JsonObject objeto, String nombre) {
        JsonElement valor = objeto.get(nombre);
        return valor != null && valor.isJsonPrimitive() && valor.getAsJsonPrimitive().isString() ? valor.getAsString() : "";
    }
}
