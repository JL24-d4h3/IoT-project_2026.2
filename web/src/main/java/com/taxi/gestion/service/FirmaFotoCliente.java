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

/** Dominio independiente: ninguna operación de hotel puede confirmar una foto de cliente. */
@Component
public final class FirmaFotoCliente {
    private final byte[] clave;
    public FirmaFotoCliente(@Value("${app.jwt.secret}") String clave) { this.clave = clave.getBytes(StandardCharsets.UTF_8); }
    public String firmar(Map<String, Object> datos) {
        try {
            var bytes = new ByteArrayOutputStream();
            var salida = new DataOutputStream(bytes);
            salida.writeUTF("foto-registro-cliente-v1");
            for (String campo : new String[]{"uid", "solicitudId", "sha256", "publicId", "url"}) {
                if (!(datos.get(campo) instanceof String valor)) throw new IllegalArgumentException();
                salida.writeUTF(valor);
            }
            if (!(datos.get("completa") instanceof Boolean completa)) throw new IllegalArgumentException();
            salida.writeBoolean(completa);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clave, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(bytes.toByteArray()));
        } catch (Exception fallo) { throw new IllegalArgumentException("Operacion de foto de cliente no valida"); }
    }
    public boolean valida(Map<String, Object> datos) {
        try {
            return datos != null && datos.get("firmaServidor") instanceof String firma && MessageDigest.isEqual(
                    firma.getBytes(StandardCharsets.US_ASCII), firmar(datos).getBytes(StandardCharsets.US_ASCII));
        } catch (RuntimeException fallo) { return false; }
    }
}
