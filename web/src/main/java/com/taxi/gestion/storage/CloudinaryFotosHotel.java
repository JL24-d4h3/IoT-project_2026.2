package com.taxi.gestion.storage;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.taxi.gestion.exception.FotoHotelNoDisponibleException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.util.Map;

/** Subida firmada por el servidor e idempotente, independiente de las fotos de taxistas. */
@Component
public class CloudinaryFotosHotel implements ProveedorFotoHotel {
    private final String cloudName, apiKey, apiSecret, carpeta;
    private Cloudinary cliente;

    public CloudinaryFotosHotel(@Value("${app.almacenamiento.cloudinary.cloud-name:}") String cloudName,
            @Value("${app.almacenamiento.cloudinary.api-key:}") String apiKey,
            @Value("${app.almacenamiento.cloudinary.api-secret:}") String apiSecret,
            @Value("${app.almacenamiento.cloudinary.carpeta:gestion-taxistas}") String carpeta) {
        this.cloudName = cloudName; this.apiKey = apiKey; this.apiSecret = apiSecret; this.carpeta = carpeta;
    }

    @Override public String publicId(String hotelHash, String solicitudId, String imagenSha256) {
        return carpeta + "/hoteles/" + hotelHash + "/" + solicitudId + "-" + imagenSha256;
    }

    @Override public String publicIdCliente(String usuarioHash, String solicitudId, String imagenSha256) {
        return carpeta + "/clientes/" + usuarioHash + "/" + solicitudId + "-" + imagenSha256;
    }

    @Override public String guardar(byte[] imagen, String publicId) {
        try {
            Map<?, ?> respuesta = subir(imagen, publicId);
            return confirmar(respuesta, publicId, cloudName);
        } catch (Exception fallo) { throw new FotoHotelNoDisponibleException(); }
    }

    protected Map<?, ?> subir(byte[] imagen, String publicId) throws Exception {
        return cliente().uploader().upload(imagen, ObjectUtils.asMap("public_id", publicId,
                "resource_type", "image", "overwrite", false));
    }

    private synchronized Cloudinary cliente() {
        if (cliente == null) {
            if (cloudName == null || cloudName.isBlank() || apiKey == null || apiKey.isBlank()
                    || apiSecret == null || apiSecret.isBlank()) throw new FotoHotelNoDisponibleException();
            cliente = new Cloudinary(ObjectUtils.asMap("cloud_name", cloudName, "api_key", apiKey,
                    "api_secret", apiSecret, "secure", true));
        }
        return cliente;
    }

    static String confirmar(Map<?, ?> respuesta, String esperado, String cloudName) {
        if (respuesta == null || !esperado.equals(respuesta.get("public_id"))
                || !"image".equals(respuesta.get("resource_type")) || !"upload".equals(respuesta.get("type"))
                || !(respuesta.get("width") instanceof Number ancho) || ancho.longValue() <= 0
                || !(respuesta.get("height") instanceof Number alto) || alto.longValue() <= 0
                || !(respuesta.get("format") instanceof String formato) || !formato.matches("jpg|jpeg|png")
                || !(respuesta.get("secure_url") instanceof String url)) throw new FotoHotelNoDisponibleException();
        URI uri = URI.create(url);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || !"res.cloudinary.com".equalsIgnoreCase(uri.getHost())
                || uri.getUserInfo() != null || uri.getFragment() != null || uri.getQuery() != null
                || !uri.getPath().startsWith("/" + cloudName + "/image/upload/")
                || !uri.getPath().endsWith("/" + esperado + "." + formato)) throw new FotoHotelNoDisponibleException();
        return url;
    }
}
