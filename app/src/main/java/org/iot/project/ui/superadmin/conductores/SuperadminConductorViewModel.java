package org.iot.project.ui.superadmin.conductores;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModel;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.iot.project.core.ResultCallback;
import org.iot.project.core.ServiceLocator;
import org.iot.project.core.SessionManager;
import org.iot.project.core.UiState;
import org.iot.project.data.repository.TaxistasAdminRepository;
import org.iot.project.data.rest.TaxistasAdminJson;
import org.iot.project.models.Cuenta;
import org.iot.project.models.Role;
import org.iot.project.models.TaxistaAdministrado;

import java.util.List;
import java.util.Objects;

/** Ficha de solo lectura, obtenida del mismo directorio administrativo autenticado. */
public final class SuperadminConductorViewModel extends ViewModel {
    private final TaxistasAdminRepository repositorio;
    private final SuperadminConductoresViewModel.SesionAdmin sesion;
    private final MutableLiveData<UiState<TaxistaAdministrado>> contenido = new MutableLiveData<>();
    private final Observer<Cuenta> observador = cuenta -> revisarSesion();
    @Nullable private String conductorId;
    @Nullable private String uid;
    private long consulta;
    private boolean visible;
    private boolean cargando;

    public SuperadminConductorViewModel() {
        this(ServiceLocator.taxistasAdmin(), new SuperadminConductoresViewModel.SesionAdmin() {
            @Override public LiveData<Cuenta> cambios() { return SessionManager.sesion(); }
            @Override public String uid() {
                FirebaseUser actual = FirebaseAuth.getInstance().getCurrentUser();
                return actual != null && actual.getUid().equals(SessionManager.getIdentidadId())
                        ? actual.getUid() : null;
            }
            @Override public boolean esSuperadmin() {
                return SessionManager.getRolActivo() == Role.SUPERADMIN;
            }
        });
    }

    SuperadminConductorViewModel(TaxistasAdminRepository repositorio,
                                SuperadminConductoresViewModel.SesionAdmin sesion) {
        this.repositorio = repositorio;
        this.sesion = sesion;
        sesion.cambios().observeForever(observador);
    }

    public LiveData<UiState<TaxistaAdministrado>> getContenido() { return contenido; }

    public void abrir(@Nullable String id) {
        try { TaxistasAdminJson.validarId(id); }
        catch (IllegalArgumentException fallo) {
            cancelarLectura();
            conductorId = null;
            contenido.setValue(UiState.error("Selecciona un conductor válido para consultar su información."));
            return;
        }
        if (!Objects.equals(conductorId, id)) {
            cancelarLectura();
            conductorId = id;
            contenido.setValue(UiState.loading());
        }
        if (visible) cargar();
    }

    public void iniciar() {
        visible = true;
        revisarSesion();
        cargar();
    }

    public void detener() {
        visible = false;
        cancelarLectura();
    }

    public void reintentar() {
        revisarSesion();
        cargar();
    }

    private void revisarSesion() {
        String actual = sesion.esSuperadmin() ? sesion.uid() : null;
        if (Objects.equals(uid, actual)) return;
        cancelarLectura();
        uid = actual;
        contenido.setValue(UiState.loading());
        if (visible) cargar();
    }

    private void cargar() {
        if (!visible || cargando || conductorId == null) return;
        if (uid == null || !sesion.esSuperadmin()) {
            contenido.setValue(UiState.error("Inicia sesión como superadministrador para consultar este conductor."));
            return;
        }
        final String cuenta = uid;
        final String id = conductorId;
        final long solicitud = ++consulta;
        cargando = true;
        contenido.setValue(UiState.loading());
        repositorio.listar(new ResultCallback<List<TaxistaAdministrado>>() {
            @Override public void onExito(@NonNull List<TaxistaAdministrado> datos) {
                if (!vigente(cuenta, id, solicitud)) return;
                cargando = false;
                for (TaxistaAdministrado taxista : datos) {
                    if (id.equals(taxista.getId())) {
                        contenido.setValue(UiState.success(taxista));
                        return;
                    }
                }
                contenido.setValue(UiState.error("El conductor ya no aparece en el directorio. Vuelve a la lista y actualízala."));
            }
            @Override public void onError(@NonNull String mensaje) {
                if (!vigente(cuenta, id, solicitud)) return;
                cargando = false;
                contenido.setValue(UiState.error(mensaje));
            }
        });
    }

    private boolean vigente(String cuenta, String id, long solicitud) {
        return visible && solicitud == consulta && Objects.equals(id, conductorId)
                && Objects.equals(cuenta, uid) && Objects.equals(cuenta, sesion.uid()) && sesion.esSuperadmin();
    }

    private void cancelarLectura() { consulta++; cargando = false; }

    @Override protected void onCleared() {
        cancelarLectura();
        sesion.cambios().removeObserver(observador);
    }
}
