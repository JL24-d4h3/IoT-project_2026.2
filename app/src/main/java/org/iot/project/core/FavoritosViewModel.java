package org.iot.project.core;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import org.iot.project.data.repository.FavoritosRepository;
import org.iot.project.models.Role;

import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Favoritos del cliente, compartidos entre Inicio, Buscar y el detalle del
 * hotel mientras la aplicación está visible.
 *
 * <p>Es el mismo motivo que {@link AvisosClienteViewModel}: si cada pantalla
 * guardara su propio "¿es favorito?" en memoria, marcarlo en una y cambiar de
 * pestaña lo haría desaparecer, aunque el dato ya esté guardado. Con un solo
 * listener compartido, todas las pantallas ven el mismo conjunto a la vez.
 */
public final class FavoritosViewModel extends ViewModel {

    private final MutableLiveData<Set<String>> favoritos = new MutableLiveData<>(Collections.emptySet());
    /** Favoritos que ya se enviaron pero el listener todavía no confirmó. */
    private final MutableLiveData<Set<String>> pendientes = new MutableLiveData<>(Collections.emptySet());
    private FavoritosRepository.Suscripcion suscripcion;
    private String cuentaId;
    private long generacion;
    private boolean activo;

    /** El conjunto vigente: confirmados por Firestore, con los cambios en vuelo ya aplicados. */
    @NonNull
    public LiveData<Set<String>> getFavoritos() { return favoritos; }

    public void iniciar() {
        String uid = SessionManager.getUsuarioId();
        if (uid == null || SessionManager.getRolActivo() != Role.CLIENTE) {
            detener();
            cuentaId = null;
            favoritos.setValue(Collections.emptySet());
            return;
        }
        if (activo && uid.equals(cuentaId)) return;
        detener();
        cuentaId = uid;
        activo = true;
        long solicitud = ++generacion;
        suscripcion = ServiceLocator.favoritos().escuchar(uid, new ResultCallback<Set<String>>() {
            @Override public void onExito(@NonNull Set<String> datos) {
                if (!vigente(uid, solicitud)) return;
                Set<String> combinado = new HashSet<>(datos);
                combinado.addAll(pendientes.getValue());
                favoritos.setValue(combinado);
            }
            @Override public void onError(@NonNull String mensaje) {
                // Un fallo del transporte no debe vaciar lo que ya se venía mostrando.
            }
        });
    }

    public void detener() {
        activo = false;
        generacion++;
        if (suscripcion != null) suscripcion.cancelar();
        suscripcion = null;
        pendientes.setValue(Collections.emptySet());
    }

    /** Marca o quita un hotel de favoritos. Refleja el cambio al instante, sin esperar al servidor. */
    public void alternar(@NonNull String hotelId) {
        String uid = cuentaId;
        if (uid == null) return;
        boolean estaba = Boolean.TRUE.equals(favoritos.getValue() != null
                && favoritos.getValue().contains(hotelId));
        boolean marcar = !estaba;
        long solicitud = generacion;

        Set<String> actual = new HashSet<>(favoritos.getValue());
        if (marcar) actual.add(hotelId); else actual.remove(hotelId);
        favoritos.setValue(actual);

        Set<String> enVuelo = new HashSet<>(pendientes.getValue());
        if (marcar) enVuelo.add(hotelId); else enVuelo.remove(hotelId);
        pendientes.setValue(enVuelo);

        ServiceLocator.favoritos().alternar(uid, hotelId, marcar, new ResultCallback<Boolean>() {
            @Override public void onExito(@NonNull Boolean resultado) {
                if (!vigente(uid, solicitud)) return;
                Set<String> enVuelo = new HashSet<>(pendientes.getValue());
                enVuelo.remove(hotelId);
                pendientes.setValue(enVuelo);
            }
            @Override public void onError(@NonNull String mensaje) {
                if (!vigente(uid, solicitud)) return;
                // No se pudo guardar: se revierte el optimismo para no mentir sobre el estado.
                Set<String> revertido = new HashSet<>(favoritos.getValue());
                if (marcar) revertido.remove(hotelId); else revertido.add(hotelId);
                favoritos.setValue(revertido);
                Set<String> enVuelo = new HashSet<>(pendientes.getValue());
                enVuelo.remove(hotelId);
                pendientes.setValue(enVuelo);
            }
        });
    }

    private boolean vigente(String uid, long solicitud) {
        return activo && solicitud == generacion && uid.equals(cuentaId)
                && uid.equals(SessionManager.getUsuarioId()) && SessionManager.getRolActivo() == Role.CLIENTE;
    }

    @Override protected void onCleared() {
        detener();
        super.onCleared();
    }
}
