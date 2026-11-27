package com.taxi.gestion.service;

import com.google.cloud.firestore.FieldValue;
import com.taxi.gestion.dto.response.FotoHabitacionResponse;
import com.taxi.gestion.exception.ConflictoEstadoException;
import com.taxi.gestion.storage.ProveedorFotoHotel;
import com.taxi.gestion.storage.ValidadorImagen;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public final class FotosHabitacionService {
    public static final int MAX_FOTOS = 4;
    private final FotosHabitacionGateway firebase;
    private final ProveedorFotoHotel cloudinary;
    private final FirmaFotoHotel firmas;
    private final ValidadorImagen validador;

    public FotosHabitacionService(FotosHabitacionGateway firebase, ProveedorFotoHotel cloudinary,
                                 FirmaFotoHotel firmas, ValidadorImagen validador) {
        this.firebase = firebase; this.cloudinary = cloudinary; this.firmas = firmas; this.validador = validador;
    }

    public FotoHabitacionResponse subir(String uid, String hotelId, String habitacionId, String solicitudId, MultipartFile archivo) {
        FotosHotelService.validarId(hotelId);
        FotosHotelService.validarId(habitacionId);
        String solicitud = FotosHotelService.uuid(solicitudId);
        List<String> fotos = firebase.verificarHabitacion(uid, hotelId, habitacionId);
        validador.validar(archivo, "La fotografia de la habitacion");
        byte[] imagen = FotosHotelService.imagen(archivo);
        String sha = FotosHotelService.hash(imagen);
        String id = FotosHotelService.identificador(uid, hotelId, habitacionId, solicitud);
        // Incluye la habitacion para que el mismo UUID nunca reutilice una foto de otro destino.
        String destino = FotosHotelService.identificador("habitacion", hotelId, habitacionId);
        String publicId = cloudinary.publicId(destino, solicitud, sha);
        Map<String, Object> identidad = Map.of("uid", uid, "hotelId", hotelId, "habitacionId", habitacionId,
                "solicitudId", solicitud, "sha256", sha, "publicId", publicId);
        Map<String, Object> operacion = firebase.buscarOperacionHabitacion(id);
        if (operacion == null) {
            if (fotos.size() >= MAX_FOTOS) throw maximo();
            Map<String, Object> nueva = new HashMap<>(identidad);
            nueva.put("url", ""); nueva.put("completa", false); nueva.put("creadoEn", FieldValue.serverTimestamp());
            nueva.put("firmaServidor", firmas.firmar(nueva));
            operacion = firebase.reservarOperacionHabitacion(id, nueva);
        }
        Map<String, Object> guardada = operacion;
        if (!firmas.valida(guardada) || identidad.entrySet().stream()
                .anyMatch(entry -> !entry.getValue().equals(guardada.get(entry.getKey()))))
            throw new ConflictoEstadoException("La solicitud contiene otra imagen o habitacion. Selecciona la imagen de nuevo.");
        if (Boolean.TRUE.equals(operacion.get("completa"))) {
            String url = (String) operacion.get("url");
            if (!fotos.contains(url)) throw new ConflictoEstadoException(
                    "La fotografia ya se retiro de la habitacion. Seleccionala otra vez para crear una nueva subida.");
            return new FotoHabitacionResponse(hotelId, habitacionId, solicitud, url, fotos);
        }
        if (fotos.size() >= MAX_FOTOS) throw maximo();
        String url = cloudinary.guardar(imagen, publicId);
        Map<String, Object> completa = new HashMap<>(identidad);
        completa.put("creadoEn", operacion.get("creadoEn"));
        completa.put("url", url); completa.put("completa", true); completa.put("firmaServidor", firmas.firmar(completa));
        return firebase.confirmarHabitacion(id, completa, url);
    }

    public static ConflictoEstadoException maximo() {
        return new ConflictoEstadoException("La habitacion admite como maximo 4 fotografias");
    }
}
