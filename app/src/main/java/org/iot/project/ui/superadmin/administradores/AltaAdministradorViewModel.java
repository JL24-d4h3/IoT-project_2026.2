package org.iot.project.ui.superadmin.administradores;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModel;
import org.iot.project.core.ResultCallback;
import org.iot.project.core.SessionManager;
import org.iot.project.core.UiState;
import org.iot.project.data.repository.AdministradoresRegistroRepository;
import org.iot.project.data.rest.AdministradoresRegistroApiRepository;
import org.iot.project.models.Cuenta;
import org.iot.project.models.NuevoAdministrador;
import org.iot.project.models.Role;
import org.iot.project.models.User;

import java.util.Objects;
import java.util.UUID;

public final class AltaAdministradorViewModel extends ViewModel {
    interface Sesion { String uid(); LiveData<Cuenta> cambios(); }
    private final AdministradoresRegistroRepository repositorio;
    private final Sesion sesion;
    private final MutableLiveData<UiState<User>> resultado = new MutableLiveData<>();
    private final Observer<Cuenta> observador = cuenta -> revisarSesion();
    private String uid, firma, solicitudId;
    private long generacion;
    private boolean enviando, completado;

    public AltaAdministradorViewModel() {
        this(new AdministradoresRegistroApiRepository(), new Sesion() {
            public String uid() { return SessionManager.getRolActivo() == Role.SUPERADMIN
                    ? SessionManager.getIdentidadId() : null; }
            public LiveData<Cuenta> cambios() { return SessionManager.sesion(); }
        });
    }

    AltaAdministradorViewModel(AdministradoresRegistroRepository repositorio, Sesion sesion) {
        this.repositorio = repositorio; this.sesion = sesion;
        uid = sesion.uid();
        sesion.cambios().observeForever(observador);
    }

    public LiveData<UiState<User>> getResultado() { return resultado; }
    public boolean estaEnviando() { return enviando; }

    public void registrar(String nombres, String apellidos, String email, String telefono,
                          String contrasena, String confirmacion) {
        revisarSesion();
        if (enviando || completado) return;
        if (uid == null) { resultado.setValue(UiState.error("Inicia sesión como superadministrador.")); return; }
        final NuevoAdministrador datos;
        try { datos = new NuevoAdministrador(nombres, apellidos, email, telefono, contrasena, confirmacion); }
        catch (IllegalArgumentException fallo) { resultado.setValue(UiState.error(fallo.getMessage())); return; }
        String actual = datos.firma();
        if (!actual.equals(firma)) { firma = actual; solicitudId = UUID.randomUUID().toString(); }
        String actor = uid;
        long version = generacion;
        enviando = true;
        resultado.setValue(UiState.loading());
        repositorio.registrar(solicitudId, datos, new ResultCallback<User>() {
            @Override public void onExito(@NonNull User usuario) {
                if (!vigente(actor, version)) return;
                enviando = false; completado = true; firma = null;
                resultado.setValue(UiState.success(usuario));
            }
            @Override public void onError(@NonNull String mensaje) {
                if (!vigente(actor, version)) return;
                enviando = false;
                resultado.setValue(UiState.error(mensaje));
            }
        });
    }

    private boolean vigente(String actor, long version) {
        return version == generacion && actor.equals(uid) && actor.equals(sesion.uid());
    }
    private void revisarSesion() {
        String actual = sesion.uid();
        if (Objects.equals(actual, uid)) return;
        generacion++; uid = actual; firma = null; solicitudId = null;
        enviando = false; completado = false;
        resultado.setValue(null);
    }
    @Override protected void onCleared() { generacion++; sesion.cambios().removeObserver(observador); }
}
