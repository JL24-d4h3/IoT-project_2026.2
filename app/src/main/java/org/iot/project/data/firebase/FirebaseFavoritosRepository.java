package org.iot.project.data.firebase;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.QuerySnapshot;

import org.iot.project.core.ResultCallback;
import org.iot.project.core.SessionManager;
import org.iot.project.data.repository.FavoritosRepository;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** Favoritos del cliente, persistidos en {@code usuarios/{uid}/favoritos/{hotelId}}. */
public final class FirebaseFavoritosRepository implements FavoritosRepository {

    private static final String SESION = "Tu sesión venció. Inicia sesión de nuevo.";

    @NonNull
    @Override
    public Suscripcion escuchar(@NonNull String uid, @NonNull ResultCallback<Set<String>> callback) {
        AtomicBoolean cerrada = new AtomicBoolean(false);
        Suscripcion suscripcion = () -> cerrada.set(true);
        if (!mismaSesion(uid)) {
            callback.onError(SESION);
            return suscripcion;
        }
        com.google.firebase.firestore.ListenerRegistration[] registro =
                new com.google.firebase.firestore.ListenerRegistration[1];
        FirebaseAuth.AuthStateListener[] autenticacion = new FirebaseAuth.AuthStateListener[1];
        autenticacion[0] = auth -> {
            if (!cerrada.get() && !mismaSesion(uid)) {
                if (registro[0] != null) registro[0].remove();
                callback.onError(SESION);
            }
        };
        FirebaseAuth.getInstance().addAuthStateListener(autenticacion[0]);
        registro[0] = bandeja(uid).addSnapshotListener(MetadataChanges.EXCLUDE,
                (documentos, error) -> {
                    if (cerrada.get()) return;
                    if (!mismaSesion(uid)) {
                        callback.onError(SESION);
                        return;
                    }
                    if (error != null) {
                        callback.onError(mensaje(error));
                        return;
                    }
                    callback.onExito(idsDe(documentos));
                });
        if (cerrada.get()) registro[0].remove();
        return () -> {
            cerrada.set(true);
            registro[0].remove();
            FirebaseAuth.getInstance().removeAuthStateListener(autenticacion[0]);
        };
    }

    @Override
    public void alternar(@NonNull String uid, @NonNull String hotelId, boolean marcar,
                         @NonNull ResultCallback<Boolean> callback) {
        if (!mismaSesion(uid) || hotelId.isEmpty() || hotelId.contains("/")) {
            callback.onError(SESION);
            return;
        }
        if (marcar) {
            Map<String, Object> datos = new HashMap<>();
            datos.put("creadoEn", FieldValue.serverTimestamp());
            bandeja(uid).document(hotelId).set(datos)
                    .addOnSuccessListener(ignorado -> callback.onExito(true))
                    .addOnFailureListener(error -> callback.onError(mensaje(error)));
        } else {
            bandeja(uid).document(hotelId).delete()
                    .addOnSuccessListener(ignorado -> callback.onExito(true))
                    .addOnFailureListener(error -> callback.onError(mensaje(error)));
        }
    }

    private static Set<String> idsDe(@NonNull QuerySnapshot documentos) {
        Set<String> ids = new HashSet<>();
        for (DocumentSnapshot documento : documentos.getDocuments()) ids.add(documento.getId());
        return ids;
    }

    private CollectionReference bandeja(String uid) {
        return FirebaseFirestore.getInstance().collection("usuarios").document(uid)
                .collection("favoritos");
    }

    private boolean mismaSesion(String uid) {
        FirebaseUser actual = FirebaseAuth.getInstance().getCurrentUser();
        return !uid.isEmpty() && actual != null && uid.equals(actual.getUid())
                && uid.equals(SessionManager.getUsuarioId());
    }

    private String mensaje(Exception error) {
        if (error instanceof FirebaseFirestoreException) {
            switch (((FirebaseFirestoreException) error).getCode()) {
                case PERMISSION_DENIED:
                    return "No tienes permiso para consultar o actualizar tus favoritos.";
                case UNAUTHENTICATED:
                    return SESION;
                case UNAVAILABLE:
                case DEADLINE_EXCEEDED:
                    return "No pudimos conectar con tus favoritos. Revisa tu conexión.";
                default:
                    break;
            }
        }
        return "No pudimos actualizar tus favoritos.";
    }
}
