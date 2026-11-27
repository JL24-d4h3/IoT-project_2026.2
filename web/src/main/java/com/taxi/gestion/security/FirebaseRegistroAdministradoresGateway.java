package com.taxi.gestion.security;

import com.google.api.gax.rpc.ApiException;
import com.google.api.gax.rpc.StatusCode;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldValue;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.UserRecord;
import com.taxi.gestion.exception.ConflictoEstadoException;
import com.taxi.gestion.exception.RecursoDuplicadoException;
import com.taxi.gestion.exception.RegistroAdministradorNoDisponibleException;
import com.taxi.gestion.exception.ReglaNegocioException;
import com.taxi.gestion.service.RegistroAdministradoresGateway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

@Component
public final class FirebaseRegistroAdministradoresGateway implements RegistroAdministradoresGateway {
    private static final String SOLICITUD = "altaAdminHotelSolicitud";
    private static final String ACTOR = "altaAdminHotelActor";
    private static final String COMPLETA = "altaAdminHotelCompleta";
    private final TokensFirebaseAdmin tokens;
    private final String proyecto;

    public FirebaseRegistroAdministradoresGateway(TokensFirebaseAdmin tokens,
            @Value("${FIREBASE_PROJECT_ID:}") String proyecto) {
        this.tokens = tokens; this.proyecto = proyecto == null ? "" : proyecto.trim();
    }

    @Override public Map<String, Object> buscarSolicitud(String id) {
        return ejecutar(() -> leer(db().collection("altasAdministradores").document(id)));
    }
    @Override public Map<String, Object> reservarSolicitud(String id, Map<String, Object> datos) {
        return ejecutar(() -> crear(db().collection("altasAdministradores").document(id), datos));
    }
    @Override public Cuenta buscarCuenta(String uid) {
        return ejecutar(() -> {
            try { return cuenta(auth().getUser(uid)); }
            catch (FirebaseAuthException fallo) {
                if (es(fallo, "USER_NOT_FOUND")) return null;
                throw fallo;
            }
        });
    }
    @Override public Cuenta crearCuenta(String uid, String nombre, String email, String contrasena) {
        return ejecutar(() -> {
            try {
                return cuenta(auth().createUser(new UserRecord.CreateRequest().setUid(uid)
                        .setEmail(email).setDisplayName(nombre).setPassword(contrasena)
                        .setEmailVerified(false).setDisabled(true)));
            } catch (FirebaseAuthException fallo) {
                if (es(fallo, "UID_ALREADY_EXISTS")) return cuenta(auth().getUser(uid));
                if (es(fallo, "EMAIL_ALREADY_EXISTS"))
                    throw new RecursoDuplicadoException("Ya existe una cuenta con ese correo. No se cambio su rol ni su contrasena.");
                if (fallo.getErrorCode() == com.google.firebase.ErrorCode.INVALID_ARGUMENT)
                    throw new ReglaNegocioException("Firebase rechazo el correo o la contrasena. Revisa los requisitos de la cuenta.");
                throw fallo;
            } catch (IllegalArgumentException fallo) {
                throw new ReglaNegocioException("Revisa el correo, nombre y requisitos de la contrasena.");
            }
        });
    }
    @Override public Cuenta asociarCuenta(String uid, String solicitud, String actor) {
        return ejecutar(() -> {
            UserRecord actual = auth().getUser(uid);
            Map<String, Object> claims = new HashMap<>(actual.getCustomClaims());
            if (claims.containsKey(SOLICITUD) || claims.containsKey(ACTOR)) {
                comprobar(actual, solicitud, actor);
                return cuenta(actual);
            }
            if (!actual.isDisabled()) throw conflicto();
            claims.put(SOLICITUD, solicitud); claims.put(ACTOR, actor); claims.put(COMPLETA, false);
            auth().setCustomUserClaims(uid, claims);
            return new Cuenta(actual.getUid(), actual.getEmail(), actual.getDisplayName(), true, solicitud, actor, false);
        });
    }
    @Override public Map<String, Object> buscarPerfil(String uid) {
        return ejecutar(() -> leer(db().collection("usuarios").document(uid)));
    }
    @Override public Map<String, Object> crearPerfil(String uid, Map<String, Object> datos) {
        return ejecutar(() -> crear(db().collection("usuarios").document(uid), datos));
    }
    @Override public Cuenta activarCuenta(String uid, String solicitud, String actor) {
        return ejecutar(() -> {
            UserRecord actual = auth().getUser(uid);
            comprobar(actual, solicitud, actor);
            if (Boolean.TRUE.equals(actual.getCustomClaims().get(COMPLETA))) return cuenta(actual);
            return cuenta(auth().updateUser(new UserRecord.UpdateRequest(uid).setDisabled(false)));
        });
    }
    @Override public void completarCuenta(String uid, String solicitud, String actor) {
        ejecutar(() -> {
            UserRecord actual = auth().getUser(uid);
            comprobar(actual, solicitud, actor);
            Map<String, Object> claims = new HashMap<>(actual.getCustomClaims());
            claims.put(COMPLETA, true);
            auth().setCustomUserClaims(uid, claims);
            return null;
        });
    }
    @Override public void completarPerfil(String uid) {
        ejecutar(() -> {
            db().collection("usuarios").document(uid).update(Map.of("altaCompleta", true,
                    "actualizadoEn", FieldValue.serverTimestamp())).get(15, TimeUnit.SECONDS);
            return null;
        });
    }

    private FirebaseAuth auth() throws Exception {
        if (proyecto.isBlank()) throw new RegistroAdministradorNoDisponibleException();
        return tokens.autenticador(proyecto);
    }
    private Firestore db() throws Exception {
        if (proyecto.isBlank()) throw new RegistroAdministradorNoDisponibleException();
        return tokens.firestore(proyecto);
    }
    private static Map<String, Object> leer(DocumentReference doc) throws Exception {
        DocumentSnapshot snapshot = doc.get().get(15, TimeUnit.SECONDS);
        return snapshot.exists() ? snapshot.getData() : null;
    }
    private static Map<String, Object> crear(DocumentReference doc, Map<String, Object> datos) throws Exception {
        try {
            doc.create(datos).get(15, TimeUnit.SECONDS);
            return new HashMap<>(datos);
        } catch (ExecutionException fallo) {
            if (fallo.getCause() instanceof ApiException api
                    && api.getStatusCode().getCode() == StatusCode.Code.ALREADY_EXISTS) return leer(doc);
            throw fallo;
        }
    }
    private static Cuenta cuenta(UserRecord registro) {
        Map<String, Object> claims = registro.getCustomClaims();
        return new Cuenta(registro.getUid(), registro.getEmail(), registro.getDisplayName(), registro.isDisabled(),
                claims.get(SOLICITUD) instanceof String solicitud ? solicitud : null,
                claims.get(ACTOR) instanceof String actor ? actor : null,
                Boolean.TRUE.equals(claims.get(COMPLETA)));
    }
    private static void comprobar(UserRecord registro, String solicitud, String actor) {
        if (!solicitud.equals(registro.getCustomClaims().get(SOLICITUD))
                || !actor.equals(registro.getCustomClaims().get(ACTOR))) throw conflicto();
    }
    private static ConflictoEstadoException conflicto() {
        return new ConflictoEstadoException("La cuenta no pertenece a esta solicitud de registro");
    }
    private static boolean es(FirebaseAuthException fallo, String codigo) {
        return fallo.getAuthErrorCode() != null && codigo.equals(fallo.getAuthErrorCode().name());
    }
    private static <T> T ejecutar(Callable<T> trabajo) {
        try { return trabajo.call(); }
        catch (ConflictoEstadoException | RecursoDuplicadoException | RegistroAdministradorNoDisponibleException | ReglaNegocioException fallo) { throw fallo; }
        catch (InterruptedException fallo) { Thread.currentThread().interrupt(); throw new RegistroAdministradorNoDisponibleException(); }
        catch (Exception fallo) { throw new RegistroAdministradorNoDisponibleException(); }
    }
}
