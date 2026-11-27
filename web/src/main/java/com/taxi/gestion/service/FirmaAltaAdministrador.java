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

/** La reserva no confia en permisos de Firestore: solo el servidor puede firmarla. */
@Component
public final class FirmaAltaAdministrador {
    private final byte[] clave;
    public FirmaAltaAdministrador(@Value("${app.jwt.secret}") String clave) {
        this.clave = clave.getBytes(StandardCharsets.UTF_8);
    }
    public String firmar(Map<String, Object> datos) {
        try {
            var bytes = new ByteArrayOutputStream();
            var salida = new DataOutputStream(bytes);
            salida.writeUTF("alta-admin-hotel-v1");
            for (String campo : new String[]{"uid", "solicitudId", "creadoPor", "nombres", "apellidos", "email", "telefono"}) {
                if (!(datos.get(campo) instanceof String valor)) throw new IllegalArgumentException();
                salida.writeUTF(valor);
            }
            Mac hmac = Mac.getInstance("HmacSHA256");
            hmac.init(new SecretKeySpec(clave, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hmac.doFinal(bytes.toByteArray()));
        } catch (Exception fallo) { throw new IllegalArgumentException("Reserva de alta no valida"); }
    }
    public boolean valida(Map<String, Object> datos) {
        try {
            return datos.get("firmaServidor") instanceof String firma && MessageDigest.isEqual(
                    firma.getBytes(StandardCharsets.US_ASCII), firmar(datos).getBytes(StandardCharsets.US_ASCII));
        } catch (RuntimeException fallo) { return false; }
    }
}
