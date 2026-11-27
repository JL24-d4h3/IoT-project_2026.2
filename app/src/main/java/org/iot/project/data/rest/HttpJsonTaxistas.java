package org.iot.project.data.rest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Transporte JSON sin reintentos de escritura ni redirecciones de credenciales. */
public final class HttpJsonTaxistas {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private final URI base;

    public HttpJsonTaxistas(String baseUrl, boolean permitirHttp) throws ApiException {
        try {
            URI candidata = URI.create(baseUrl == null ? "" : baseUrl.trim());
            boolean https = "https".equalsIgnoreCase(candidata.getScheme());
            boolean http = "http".equalsIgnoreCase(candidata.getScheme());
            if ((!https && !(permitirHttp && http)) || candidata.getHost() == null
                    || candidata.getUserInfo() != null || candidata.getQuery() != null
                    || candidata.getFragment() != null) throw new IllegalArgumentException();
            base = URI.create(candidata.toString().endsWith("/")
                    ? candidata.toString() : candidata + "/");
        } catch (IllegalArgumentException error) {
            throw new ApiException(0, "Configura una URL válida para la API de taxistas. "
                    + "HTTP solo está habilitado en desarrollo.", false);
        }
    }

    public JsonElement solicitar(String metodo, String ruta, JsonObject cuerpo, String token)
            throws ApiException {
        HttpURLConnection conexion = null;
        boolean envioIniciado = false;
        try {
            if (!metodo.matches("GET|POST|PUT") || ruta == null || ruta.contains("..")
                    || ruta.contains(":") || ruta.startsWith("//")) {
                throw new ApiException(400, "La ruta de la API no es válida.");
            }
            URI relativa = URI.create(ruta.startsWith("/") ? ruta.substring(1) : ruta);
            if (relativa.isAbsolute() || relativa.getRawAuthority() != null) {
                throw new ApiException(400, "La ruta de la API no es válida.");
            }
            conexion = (HttpURLConnection) base.resolve(relativa).toURL().openConnection();
            conexion.setRequestMethod(metodo);
            conexion.setConnectTimeout(8000);
            conexion.setReadTimeout(12000);
            conexion.setInstanceFollowRedirects(false);
            conexion.setRequestProperty("Accept", "application/json");
            if (token != null && !token.isEmpty()) {
                if (token.contains("\n") || token.contains("\r")) {
                    throw new ApiException(401, "La sesión del taxista no es válida.");
                }
                conexion.setRequestProperty("Authorization", "Bearer " + token);
            }
            if (cuerpo != null) {
                byte[] bytes = cuerpo.toString().getBytes(StandardCharsets.UTF_8);
                conexion.setDoOutput(true);
                conexion.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                conexion.setFixedLengthStreamingMode(bytes.length);
                try (java.io.OutputStream salida = conexion.getOutputStream()) {
                    envioIniciado = true;
                    salida.write(bytes);
                }
            } else {
                envioIniciado = true;
            }
            int status = conexion.getResponseCode();
            if (status >= 300 && status < 400) {
                throw new ApiException(status, "La API redirigió la petición. Revisa su URL base.");
            }
            String contenido = leer(status >= 200 && status < 300
                    ? conexion.getInputStream() : conexion.getErrorStream());
            JsonElement json = null;
            try {
                if (!contenido.isBlank()) json = JsonParser.parseString(contenido);
            } catch (RuntimeException formato) {
                if (status >= 200 && status < 300) {
                    throw new ApiException(0, "La API respondió con un formato inesperado. "
                            + "Comprueba el estado antes de repetir la operación.");
                }
            }
            if (status < 200 || status >= 300) throw new ApiException(status, mensaje(status, json));
            if (json == null || (!json.isJsonObject() && !json.isJsonArray())) {
                throw new ApiException(0, "La API no devolvió el resultado de la operación.");
            }
            return json;
        } catch (ApiException error) {
            throw error;
        } catch (IOException error) {
            throw new ApiException(0, "No pudimos contactar con la API de taxistas. "
                    + "Comprueba que el backend esté iniciado y la dirección de localhost sea accesible.",
                    envioIniciado);
        } catch (IllegalArgumentException error) {
            throw new ApiException(400, "La petición a la API no es válida.");
        } finally {
            if (conexion != null) conexion.disconnect();
        }
    }

    private static String leer(InputStream stream) throws IOException, ApiException {
        if (stream == null) return "";
        try (InputStream entrada = stream; ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int cantidad;
            while ((cantidad = entrada.read(buffer)) != -1) {
                if (salida.size() + cantidad > MAX_BYTES) {
                    throw new ApiException(0, "La respuesta de la API es demasiado grande.");
                }
                salida.write(buffer, 0, cantidad);
            }
            return salida.toString(StandardCharsets.UTF_8.name());
        }
    }

    /** Una foto JPEG por petición, sin seguir redirecciones ni repetir un envío ambiguo. */
    public JsonObject subirFotoHotel(String ruta, String solicitudId, byte[] imagen, String token)
            throws ApiException {
        HttpURLConnection conexion = null;
        boolean envioIniciado = false;
        try {
            if (ruta == null || ruta.contains("..") || ruta.contains(":") || ruta.startsWith("//")
                    || ruta.contains("?") || ruta.contains("#") || solicitudId == null
                    || !solicitudId.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))
                throw new ApiException(400, "La solicitud de foto no es válida.", false);
            if (imagen == null || imagen.length < 3 || imagen.length > 5 * 1024 * 1024
                    || (imagen[0] & 255) != 255 || (imagen[1] & 255) != 216 || (imagen[2] & 255) != 255)
                throw new ApiException(400, "Selecciona una imagen válida de hasta 5 MB.", false);
            if (token == null || token.isBlank() || token.length() > 16384 || token.contains("\r") || token.contains("\n"))
                throw new ApiException(401, "Inicia sesión de nuevo para subir las fotografías.", false);
            URI relativa = URI.create(ruta.startsWith("/") ? ruta.substring(1) : ruta);
            if (relativa.isAbsolute() || relativa.getRawAuthority() != null)
                throw new ApiException(400, "La ruta de subida no es válida.", false);
            String limite = "hotel-" + UUID.randomUUID();
            byte[] inicio = ("--" + limite + "\r\nContent-Disposition: form-data; name=\"solicitudId\"\r\n\r\n"
                    + solicitudId + "\r\n--" + limite
                    + "\r\nContent-Disposition: form-data; name=\"archivo\"; filename=\"hotel.jpg\"\r\n"
                    + "Content-Type: image/jpeg\r\n\r\n").getBytes(StandardCharsets.UTF_8);
            byte[] finalizacion = ("\r\n--" + limite + "--\r\n").getBytes(StandardCharsets.UTF_8);
            conexion = (HttpURLConnection) base.resolve(relativa).toURL().openConnection();
            conexion.setRequestMethod("POST");
            conexion.setConnectTimeout(8000);
            conexion.setReadTimeout(60000);
            conexion.setInstanceFollowRedirects(false);
            conexion.setRequestProperty("Authorization", "Bearer " + token);
            conexion.setRequestProperty("Accept", "application/json");
            conexion.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + limite);
            conexion.setDoOutput(true);
            conexion.setFixedLengthStreamingMode(inicio.length + imagen.length + finalizacion.length);
            try (java.io.OutputStream salida = conexion.getOutputStream()) {
                envioIniciado = true;
                salida.write(inicio); salida.write(imagen); salida.write(finalizacion);
            }
            int status = conexion.getResponseCode();
            if (status >= 300 && status < 400)
                throw new ApiException(status, "La subida fue redirigida. Revisa la URL de la API antes de reintentar.", true);
            String contenido = leer(status >= 400 ? conexion.getErrorStream() : conexion.getInputStream());
            JsonElement respuesta = null;
            try { if (!contenido.isBlank()) respuesta = JsonParser.parseString(contenido); }
            catch (RuntimeException invalido) { /* El estado HTTP se traduce sin mostrar contenido ajeno. */ }
            if (status < 200 || status >= 300) throw new ApiException(status, mensajeFoto(status, respuesta));
            if (respuesta == null || !respuesta.isJsonObject())
                throw new ApiException(0, "No se confirmó la subida. Reintenta la misma fotografía para comprobarla.", true);
            return respuesta.getAsJsonObject();
        } catch (ApiException fallo) { throw fallo; }
        catch (IOException fallo) {
            throw new ApiException(0, "No pudimos confirmar la subida. Revisa la conexión y reintenta las fotos pendientes.", envioIniciado);
        } catch (IllegalArgumentException fallo) {
            throw new ApiException(400, "La solicitud de fotografía no es válida.", false);
        } finally { if (conexion != null) conexion.disconnect(); }
    }

    private static String mensajeFoto(int status, JsonElement json) {
        if (status < 500 && json != null && json.isJsonObject()) {
            JsonElement campo = json.getAsJsonObject().get("mensaje");
            if (campo != null && campo.isJsonPrimitive() && campo.getAsJsonPrimitive().isString()) {
                String texto = campo.getAsString().trim();
                if (!texto.isEmpty() && texto.length() <= 500) return texto;
            }
        }
        return switch (status) {
            case 400, 413, 415 -> "La imagen no es válida o supera el tamaño permitido.";
            case 401 -> "Tu sesión venció. Inicia sesión de nuevo para subir fotos.";
            case 403 -> "Tu cuenta no tiene permiso para subir fotos a este hotel.";
            case 404 -> "No encontramos el hotel para asociar la fotografía.";
            case 409 -> "El hotel o la fotografía cambió. Actualiza la galería antes de continuar.";
            default -> "No se confirmó la subida. Reintenta la misma fotografía cuando se restablezca la conexión.";
        };
    }

    private static String mensaje(int status, JsonElement json) {
        if (status < 500 && json != null && json.isJsonObject()) {
            JsonElement mensaje = json.getAsJsonObject().get("mensaje");
            if (mensaje != null && mensaje.isJsonPrimitive() && mensaje.getAsJsonPrimitive().isString()) {
                String texto = mensaje.getAsString().trim();
                if (!texto.isEmpty() && texto.length() <= 500) return texto;
            }
        }
        switch (status) {
            case 400: return "Revisa los datos enviados al sistema de taxistas.";
            case 401: return "El acceso no es válido o la sesión del taxista venció. Inicia sesión de nuevo.";
            case 403: return "El sistema de taxistas no permite esta operación con tu cuenta.";
            case 404: return "No encontramos el recurso en el sistema de taxistas.";
            case 409: return "El servicio cambió o ya fue tomado. Actualiza antes de continuar.";
            default: return "El sistema de taxistas no está disponible. Inténtalo más tarde.";
        }
    }
}
