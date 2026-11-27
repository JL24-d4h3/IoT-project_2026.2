package com.taxi.gestion.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;

/** La URL confirmada solo puede proceder del servidor, incluso con reglas Firestore amplias. */
@Component
public final class FirmaFotoHotel {
    private final byte[] clave;
    public FirmaFotoHotel(@Value("${app.jwt.secret}") String clave) { this.clave = clave.getBytes(StandardCharsets.UTF_8); }
    public String firmar(Map<String, Object> datos) {
        try {
            var bytes = new ByteArrayOutputStream();
            var salida = new DataOutputStream(bytes);
            boolean habitacion = datos.containsKey("habitacionId");
            salida.writeUTF(habitacion ? "foto-habitacion-v1" : "foto-hotel-v1");
            if (habitacion) {
                if (!(datos.get("habitacionId") instanceof String id) || id.isBlank()) throw new IllegalArgumentException();
                salida.writeUTF(id);
            }
            for (String campo : new String[]{"uid", "hotelId", "solicitudId", "sha256", "publicId", "url"}) {
                if (!(datos.get(campo) instanceof String valor)) throw new IllegalArgumentException();
                salida.writeUTF(valor);
            }
            if (!(datos.get("completa") instanceof Boolean completa)) throw new IllegalArgumentException();
            salida.writeBoolean(completa);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clave, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(bytes.toByteArray()));
        } catch (Exception fallo) { throw new IllegalArgumentException("Operacion de foto no valida"); }
    }
    public boolean valida(Map<String, Object> datos) {
        try {
            return datos != null && datos.get("firmaServidor") instanceof String firma && MessageDigest.isEqual(
                    firma.getBytes(StandardCharsets.US_ASCII), firmar(datos).getBytes(StandardCharsets.US_ASCII));
        } catch (RuntimeException fallo) { return false; }
    }
}
