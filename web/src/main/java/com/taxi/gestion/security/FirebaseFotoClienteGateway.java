package com.taxi.gestion.security;

import com.google.api.gax.rpc.ApiException;
import com.google.api.gax.rpc.StatusCode;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.FieldValue;
import com.google.cloud.firestore.Firestore;
import com.taxi.gestion.dto.response.FotoClienteResponse;
import com.taxi.gestion.exception.AccesoNoAutorizadoException;
import com.taxi.gestion.exception.ConflictoEstadoException;
import com.taxi.gestion.exception.FotoHotelNoDisponibleException;
import com.taxi.gestion.exception.ReglaNegocioException;
import com.taxi.gestion.service.FirmaFotoCliente;
import com.taxi.gestion.service.FotoClienteGateway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.time.LocalDate;
import java.time.DateTimeException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

@Component
public final class FirebaseFotoClienteGateway implements FotoClienteGateway {
    private static final String OPERACIONES = "subidasFotosClientes";
    private final TokensFirebaseAdmin tokens;
    private final FirmaFotoCliente firmas;
    private final String proyecto;
    public FirebaseFotoClienteGateway(TokensFirebaseAdmin tokens, FirmaFotoCliente firmas,
            @Value("${FIREBASE_PROJECT_ID:}") String proyecto) {
        this.tokens = tokens; this.firmas = firmas; this.proyecto = proyecto == null ? "" : proyecto.trim();
    }

    @Override public Map<String, Object> verificarCliente(String uid, String solicitudId) {
        return ejecutar(() -> {
            Map<String, Object> perfil = db().collection("usuarios").document(uid).get().get(15, TimeUnit.SECONDS).getData();
            comprobarCliente(uid, solicitudId, perfil);
            return perfil;
        });
    }
    @Override public Map<String, Object> buscarOperacion(String id) {
        return ejecutar(() -> db().collection(OPERACIONES).document(id).get().get(15, TimeUnit.SECONDS).getData());
    }
    @Override public Map<String, Object> reservarOperacion(String id, Map<String, Object> datos) {
        return ejecutar(() -> {
            DocumentReference referencia = db().collection(OPERACIONES).document(id);
            try { referencia.create(datos).get(15, TimeUnit.SECONDS); return new HashMap<>(datos); }
            catch (ExecutionException fallo) {
                if (fallo.getCause() instanceof ApiException api
                        && api.getStatusCode().getCode() == StatusCode.Code.ALREADY_EXISTS)
                    return referencia.get().get(15, TimeUnit.SECONDS).getData();
                throw fallo;
            }
        });
    }
    @Override public FotoClienteResponse confirmar(String id, Map<String, Object> operacion, String url) {
        return ejecutar(() -> {
            String uid = (String) operacion.get("uid"), solicitud = (String) operacion.get("solicitudId");
            Firestore db = db();
            DocumentReference perfilRef = db.collection("usuarios").document(uid);
            DocumentReference operacionRef = db.collection(OPERACIONES).document(id);
            return db.runTransaction(tx -> {
                Map<String, Object> perfil = tx.get(perfilRef).get().getData();
                Map<String, Object> actual = tx.get(operacionRef).get().getData();
                comprobarCliente(uid, solicitud, perfil);
                comprobarOperacion(actual, operacion);
                if (!Boolean.TRUE.equals(operacion.get("completa")) || !url.equals(operacion.get("url"))) throw conflicto();
                boolean terminada = Boolean.TRUE.equals(actual.get("completa"));
                if (terminada) {
                    if (!url.equals(actual.get("url")) || !url.equals(perfil.get("fotoUrl"))
                            || !Boolean.TRUE.equals(perfil.get("registroCompleto"))) throw conflicto();
                } else {
                    if (!Boolean.FALSE.equals(perfil.get("registroCompleto"))) throw conflicto();
                    tx.update(perfilRef, Map.of("fotoUrl", url, "registroCompleto", true,
                            "actualizadoEn", FieldValue.serverTimestamp()));
                    Map<String, Object> completa = new HashMap<>(operacion);
                    completa.put("actualizadoEn", FieldValue.serverTimestamp());
                    tx.set(operacionRef, completa);
                }
                return new FotoClienteResponse(uid, solicitud, url);
            }).get(20, TimeUnit.SECONDS);
        });
    }

    static void comprobarCliente(String uid, String solicitud, Map<String, Object> perfil) {
        if (uid == null || uid.isBlank() || uid.contains("/") || perfil == null
                || !"CLIENTE".equals(perfil.get("rol")) || !Boolean.TRUE.equals(perfil.get("activo")))
            throw new AccesoNoAutorizadoException("Solo el cliente activo puede completar su fotografia de registro");
        if (solicitud == null || !solicitud.equals(perfil.get("solicitudRegistroFoto"))
                || !(perfil.get("registroCompleto") instanceof Boolean)) throw conflicto();
        requerido(perfil, "nombres", 100); requerido(perfil, "apellidos", 100);
        String tipo = requerido(perfil, "tipoDocumento", 30), numero = requerido(perfil, "numeroDocumento", 30);
        if (!("DNI".equals(tipo) ? numero.matches("[0-9]{8}")
                : ("PASAPORTE".equals(tipo) || "CARNET_EXTRANJERIA".equals(tipo)) && numero.matches("[A-Za-z0-9]{3,30}")))
            throw new ReglaNegocioException("Completa un documento de identidad valido antes de subir la fotografia");
        String nacimiento = requerido(perfil, "fechaNacimiento", 10);
        try {
            LocalDate fecha = LocalDate.parse(nacimiento);
            if (!fecha.toString().equals(nacimiento) || fecha.isBefore(LocalDate.of(1900, 1, 1)) || fecha.isAfter(LocalDate.now()))
                throw new DateTimeException("Fecha fuera del rango");
        } catch (DateTimeException fallo) { throw new ReglaNegocioException("Completa una fecha de nacimiento valida"); }
        if (!requerido(perfil, "email", 254).matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
            throw new ReglaNegocioException("Completa un correo electronico valido");
        String telefono = requerido(perfil, "telefono", 40);
        if (!telefono.matches("\\+?[0-9\\s().-]+") || !telefono.replaceAll("[^0-9]", "").matches("[0-9]{7,15}"))
            throw new ReglaNegocioException("Completa un telefono valido");
        requerido(perfil, "direccion", 300);
    }
    private static String requerido(Map<String, Object> perfil, String campo, int limite) {
        if (!(perfil.get(campo) instanceof String texto) || texto.trim().isEmpty() || texto.indexOf(0) >= 0 || texto.trim().length() > limite)
            throw new ReglaNegocioException("Completa los datos obligatorios del cliente antes de subir la fotografia");
        return texto.trim();
    }
    private void comprobarOperacion(Map<String, Object> actual, Map<String, Object> completa) {
        if (!firmas.valida(actual) || !firmas.valida(completa)
                || List.of("uid", "solicitudId", "sha256", "publicId").stream()
                .anyMatch(campo -> !completa.get(campo).equals(actual.get(campo)))) throw conflicto();
    }
    private static ConflictoEstadoException conflicto() {
        return new ConflictoEstadoException("Esta solicitud no corresponde a la fotografia pendiente del registro. Reintenta la misma imagen.");
    }
    private Firestore db() throws Exception {
        if (proyecto.isBlank()) throw new FotoHotelNoDisponibleException();
        return tokens.firestore(proyecto);
    }
    private static <T> T ejecutar(Callable<T> trabajo) {
        try { return trabajo.call(); }
        catch (AccesoNoAutorizadoException | ConflictoEstadoException | ReglaNegocioException | FotoHotelNoDisponibleException fallo) { throw fallo; }
        catch (InterruptedException fallo) { Thread.currentThread().interrupt(); throw new FotoHotelNoDisponibleException(); }
        catch (ExecutionException fallo) {
            Throwable causa = fallo;
            for (int nivel = 0; causa != null && nivel < 12; nivel++, causa = causa.getCause()) {
                if (causa instanceof AccesoNoAutorizadoException denegado) throw denegado;
                if (causa instanceof ConflictoEstadoException conflicto) throw conflicto;
                if (causa instanceof ReglaNegocioException invalido) throw invalido;
            }
            throw new FotoHotelNoDisponibleException();
        }
        catch (Exception fallo) { throw new FotoHotelNoDisponibleException(); }
    }
}
