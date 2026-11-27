package com.taxi.gestion.service;

import com.google.cloud.firestore.FieldValue;
import com.taxi.gestion.dto.response.FotoHotelResponse;
import com.taxi.gestion.exception.ConflictoEstadoException;
import com.taxi.gestion.exception.FotoHotelNoDisponibleException;
import com.taxi.gestion.exception.ReglaNegocioException;
import com.taxi.gestion.storage.ProveedorFotoHotel;
import com.taxi.gestion.storage.ValidadorImagen;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public final class FotosHotelService {
    public static final int MAX_FOTOS = 12;
    private final FotosHotelGateway firebase;
    private final ProveedorFotoHotel cloudinary;
    private final FirmaFotoHotel firmas;
    private final ValidadorImagen validador;

    public FotosHotelService(FotosHotelGateway firebase, ProveedorFotoHotel cloudinary,
                            FirmaFotoHotel firmas, ValidadorImagen validador) {
        this.firebase = firebase; this.cloudinary = cloudinary; this.firmas = firmas; this.validador = validador;
    }

    public FotoHotelResponse subir(String uid, String hotelId, String solicitudId, MultipartFile archivo) {
        validarId(hotelId);
        String solicitud = uuid(solicitudId);
        List<String> fotos = firebase.verificarAsignacion(uid, hotelId);
        validador.validar(archivo, "La fotografia del hotel");
        byte[] imagen = imagen(archivo);
        String sha = hash(imagen);
        String id = identificador(uid, hotelId, solicitud);
        String publicId = cloudinary.publicId(hash(hotelId.getBytes(StandardCharsets.UTF_8)), solicitud, sha);
        Map<String, Object> identidad = Map.of("uid", uid, "hotelId", hotelId, "solicitudId", solicitud,
                "sha256", sha, "publicId", publicId);
        Map<String, Object> operacion = firebase.buscarOperacion(id);
        if (operacion == null) {
            if (fotos.size() >= MAX_FOTOS) throw maximo();
            Map<String, Object> nueva = new HashMap<>(identidad);
            nueva.put("url", ""); nueva.put("completa", false); nueva.put("creadoEn", FieldValue.serverTimestamp());
            nueva.put("firmaServidor", firmas.firmar(nueva));
            operacion = firebase.reservarOperacion(id, nueva);
        }
        comprobar(operacion, identidad);
        if (Boolean.TRUE.equals(operacion.get("completa"))) {
            String url = (String) operacion.get("url");
            if (!fotos.contains(url)) throw new ConflictoEstadoException(
                    "La fotografia ya se retiro del hotel. Seleccionala otra vez para crear una nueva subida.");
            return new FotoHotelResponse(hotelId, solicitud, url, fotos);
        }
        if (fotos.size() >= MAX_FOTOS) throw maximo();
        String url = cloudinary.guardar(imagen, publicId);
        Map<String, Object> completa = new HashMap<>(identidad);
        completa.put("creadoEn", operacion.get("creadoEn"));
        completa.put("url", url); completa.put("completa", true); completa.put("firmaServidor", firmas.firmar(completa));
        return firebase.confirmar(id, completa, url);
    }

    private void comprobar(Map<String, Object> operacion, Map<String, Object> identidad) {
        if (!firmas.valida(operacion) || identidad.entrySet().stream()
                .anyMatch(entry -> !entry.getValue().equals(operacion.get(entry.getKey()))))
            throw new ConflictoEstadoException("La solicitud contiene una imagen diferente o datos no validos. Selecciona la imagen de nuevo.");
    }
    static byte[] imagen(MultipartFile archivo) {
        try {
            byte[] bytes = archivo.getBytes();
            try (var entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
                var lectores = ImageIO.getImageReaders(entrada);
                if (!lectores.hasNext()) throw new ReglaNegocioException("La fotografia debe ser una imagen JPG o PNG valida");
                var lector = lectores.next();
                try {
                    lector.setInput(entrada);
                    int ancho = lector.getWidth(0), alto = lector.getHeight(0);
                    if (ancho <= 0 || alto <= 0 || ancho > 10000 || alto > 10000 || (long) ancho * alto > 25000000L)
                        throw new ReglaNegocioException("La imagen es demasiado grande. Elige una fotografia de hasta 25 megapixeles.");
                } finally { lector.dispose(); }
            }
            return bytes;
        } catch (ReglaNegocioException fallo) { throw fallo; }
        catch (Exception fallo) { throw new ReglaNegocioException("No pudimos leer una imagen JPG o PNG valida"); }
    }
    public static void validarId(String id) {
        if (id == null || id.isBlank() || id.length() > 200 || id.contains("/") || id.equals(".") || id.equals(".."))
            throw new ReglaNegocioException("Selecciona un hotel valido");
    }
    static String uuid(String valor) {
        if (valor == null || !valor.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
            throw new ReglaNegocioException("La subida necesita un UUID valido");
        return UUID.fromString(valor).toString();
    }
    static String hash(byte[] datos) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos)); }
        catch (Exception imposible) { throw new FotoHotelNoDisponibleException(); }
    }
    static String identificador(String... campos) {
        try {
            var bytes = new ByteArrayOutputStream();
            var salida = new DataOutputStream(bytes);
            for (String campo : campos) salida.writeUTF(campo);
            return hash(bytes.toByteArray());
        } catch (Exception fallo) { throw new FotoHotelNoDisponibleException(); }
    }
    public static ConflictoEstadoException maximo() { return new ConflictoEstadoException("El hotel admite como maximo 12 fotografias"); }
}
