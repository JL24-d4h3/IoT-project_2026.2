package com.taxi.gestion.service;

import com.google.cloud.firestore.FieldValue;
import com.taxi.gestion.dto.response.FotoClienteResponse;
import com.taxi.gestion.exception.ConflictoEstadoException;
import com.taxi.gestion.storage.ProveedorFotoHotel;
import com.taxi.gestion.storage.ValidadorImagen;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

@Service
public final class FotoClienteService {
    private final FotoClienteGateway firebase;
    private final ProveedorFotoHotel cloudinary;
    private final FirmaFotoCliente firmas;
    private final ValidadorImagen validador;
    public FotoClienteService(FotoClienteGateway firebase, ProveedorFotoHotel cloudinary,
                              FirmaFotoCliente firmas, ValidadorImagen validador) {
        this.firebase = firebase; this.cloudinary = cloudinary; this.firmas = firmas; this.validador = validador;
    }

    public FotoClienteResponse subir(String uid, String solicitudId, MultipartFile archivo) {
        FotosHotelService.validarId(uid);
        String solicitud = FotosHotelService.uuid(solicitudId);
        Map<String, Object> perfil = firebase.verificarCliente(uid, solicitud);
        validador.validar(archivo, "La fotografia del cliente");
        byte[] imagen = FotosHotelService.imagen(archivo);
        String sha = FotosHotelService.hash(imagen);
        String id = FotosHotelService.identificador("registro-cliente", uid, solicitud);
        String publicId = cloudinary.publicIdCliente(FotosHotelService.hash(uid.getBytes(StandardCharsets.UTF_8)), solicitud, sha);
        Map<String, Object> identidad = Map.of("uid", uid, "solicitudId", solicitud, "sha256", sha, "publicId", publicId);
        Map<String, Object> operacion = firebase.buscarOperacion(id);
        if (operacion == null) {
            if (!Boolean.FALSE.equals(perfil.get("registroCompleto"))) throw conflicto();
            Map<String, Object> nueva = new HashMap<>(identidad);
            nueva.put("url", ""); nueva.put("completa", false); nueva.put("creadoEn", FieldValue.serverTimestamp());
            nueva.put("firmaServidor", firmas.firmar(nueva));
            operacion = firebase.reservarOperacion(id, nueva);
        }
        Map<String, Object> previa = operacion;
        if (!firmas.valida(previa) || identidad.entrySet().stream()
                .anyMatch(entry -> !entry.getValue().equals(previa.get(entry.getKey())))) throw conflicto();
        if (Boolean.TRUE.equals(operacion.get("completa"))) {
            String url = (String) operacion.get("url");
            // Revalida en transacción: una lectura previa pudo coincidir con la confirmación de otro reintento.
            return firebase.confirmar(id, operacion, url);
        }
        if (!Boolean.FALSE.equals(perfil.get("registroCompleto"))) throw conflicto();
        String url = cloudinary.guardar(imagen, publicId);
        Map<String, Object> completa = new HashMap<>(identidad);
        completa.put("creadoEn", operacion.get("creadoEn"));
        completa.put("url", url); completa.put("completa", true); completa.put("firmaServidor", firmas.firmar(completa));
        return firebase.confirmar(id, completa, url);
    }
    private static ConflictoEstadoException conflicto() {
        return new ConflictoEstadoException("La foto de registro ya se confirmo o la solicitud contiene otra imagen. Reintenta la misma fotografia.");
    }
}
