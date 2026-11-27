package org.iot.project.data.firebase;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Source;

import org.iot.project.core.ResultCallback;
import org.iot.project.core.SessionManager;
import org.iot.project.data.repository.ReportesHotelesRepository;
import org.iot.project.models.Booking;
import org.iot.project.models.Cuenta;
import org.iot.project.models.Role;

import java.util.ArrayList;
import java.util.List;

/** Reportes del superadministrador: no usa la asignación de un administrador de hotel. */
public final class FirebaseReportesHotelesRepository implements ReportesHotelesRepository {
    @Override
    public void reservas(@NonNull String hotelId, @NonNull ResultCallback<List<Booking>> callback) {
        try {
            BookingFirebase.exigirId(hotelId);
        } catch (IllegalArgumentException fallo) {
            callback.onError("Selecciona un hotel válido para consultar sus reservas.");
            return;
        }
        FirebaseUser actual = FirebaseAuth.getInstance().getCurrentUser();
        if (actual == null || !vigente(actual.getUid())) {
            callback.onError("Inicia sesión como superadministrador para consultar el reporte.");
            return;
        }
        String uid = actual.getUid();
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        // Las reglas siguen siendo la autoridad de acceso. Se comprueba además el perfil
        // del servidor para no presentar información bajo una sesión local desactualizada.
        db.collection("usuarios").document(uid).get(Source.SERVER).addOnSuccessListener(perfil -> {
            if (!vigente(uid)) {
                callback.onError(sesionCambiada());
                return;
            }
            try {
                Cuenta cuenta = PerfilFirebase.cuenta(uid, actual.getEmail(), perfil.getData());
                if (cuenta.getRol() != Role.SUPERADMIN) {
                    callback.onError("Tu cuenta no tiene acceso al reporte de hoteles.");
                    return;
                }
            } catch (IllegalArgumentException fallo) {
                callback.onError("No pudimos verificar tu perfil de superadministrador.");
                return;
            }
            db.collection("reservas").whereEqualTo("hotelId", hotelId).get(Source.SERVER)
                    .addOnSuccessListener(documentos -> {
                        if (!vigente(uid)) {
                            callback.onError(sesionCambiada());
                            return;
                        }
                        try {
                            List<Booking> reservas = new ArrayList<>();
                            for (DocumentSnapshot documento : documentos.getDocuments()) {
                                Booking reserva = BookingFirebase.desde(documento.getId(), documento.getData());
                                if (!hotelId.equals(reserva.getHotelId())) {
                                    throw new IllegalArgumentException("Reserva de otro hotel.");
                                }
                                reservas.add(reserva);
                            }
                            callback.onExito(reservas);
                        } catch (IllegalArgumentException fallo) {
                            callback.onError("Hay una reserva con datos inválidos. El reporte no se pudo calcular.");
                        }
                    }).addOnFailureListener(fallo -> callback.onError(
                            vigente(uid) ? mensaje(fallo) : sesionCambiada()));
        }).addOnFailureListener(fallo -> callback.onError(
                vigente(uid) ? mensaje(fallo) : sesionCambiada()));
    }

    private static boolean vigente(String uid) {
        FirebaseUser actual = FirebaseAuth.getInstance().getCurrentUser();
        return actual != null && uid.equals(actual.getUid())
                && uid.equals(SessionManager.getIdentidadId())
                && SessionManager.getRolActivo() == Role.SUPERADMIN;
    }

    private static String sesionCambiada() {
        return "Tu sesión cambió. Inicia sesión como superadministrador para consultar el reporte.";
    }

    private static String mensaje(Exception fallo) {
        if (fallo instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) fallo).getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            return "No tienes permiso para consultar el reporte de este hotel.";
        }
        return "No pudimos consultar las reservas del servidor. Revisa la conexión y actualiza el reporte.";
    }
}
