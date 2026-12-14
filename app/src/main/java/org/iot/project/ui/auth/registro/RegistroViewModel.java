package org.iot.project.ui.auth.registro;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;
import android.net.Uri;

import org.iot.project.core.ResultCallback;
import org.iot.project.core.ServiceLocator;
import org.iot.project.core.UiState;
import org.iot.project.models.Cuenta;
import org.iot.project.data.repository.AccesoRepository;
import org.iot.project.models.RegistroCliente;
import org.iot.project.models.User;
import java.util.UUID;

/**
 * Alta de un cliente desde la aplicacion (RF-001).
 *
 * <p>El cliente queda habilitado al terminar el registro (RF-002): no hay paso
 * de aprobacion, y por eso el alta devuelve la cuenta ya utilizable.
 *
 * <p>La contrasena se pasa al repositorio para crear la cuenta, sin almacenarla
 * en el estado de la pantalla. El alta vuelve al acceso para iniciar sesion.
 */
public class RegistroViewModel extends ViewModel {

    private final MutableLiveData<UiState<Cuenta>> alta = new MutableLiveData<>();
    private final SavedStateHandle guardado;
    private final AccesoRepository acceso;
    private long generacion;

    public RegistroViewModel(SavedStateHandle guardado) { this(guardado, ServiceLocator.acceso()); }
    RegistroViewModel(SavedStateHandle guardado, AccesoRepository acceso) {
        this.guardado = guardado; this.acceso = acceso;
    }

    public LiveData<String> getFoto() { return guardado.getLiveData("fotoRegistro"); }
    public String foto() { return guardado.get("fotoRegistro"); }
    public String fechaNacimiento() { return guardado.get("fechaNacimientoRegistro"); }
    public void fechaNacimiento(String fecha) { guardado.set("fechaNacimientoRegistro", fecha); }
    public boolean seleccionarFoto(Uri foto) {
        if (estaCargando() || foto == null || !"content".equals(foto.getScheme())
                || foto.getAuthority() == null || foto.getAuthority().isEmpty()) return false;
        if (!foto.toString().equals(foto())) {
            guardado.set("fotoRegistro", foto.toString());
            guardado.set("solicitudFotoRegistro", UUID.randomUUID().toString());
        }
        return true;
    }

    public LiveData<UiState<Cuenta>> getAlta() {
        return alta;
    }

    public boolean estaCargando() {
        UiState<Cuenta> estado = alta.getValue();
        return estado != null && estado.isLoading();
    }

    public void registrar(@NonNull User borrador, @NonNull String contrasena) {
        UiState<Cuenta> estado = alta.getValue();
        if (estado != null && (estado.isLoading() || estado.isSuccess())) {
            return;
        }
        try { RegistroCliente.validar(borrador); }
        catch (IllegalArgumentException error) { alta.setValue(UiState.error(error.getMessage())); return; }
        if (!org.iot.project.core.PasswordPolicy.valida(contrasena)) {
            alta.setValue(UiState.error(org.iot.project.core.PasswordPolicy.requisitos()));
            return;
        }
        String foto = foto();
        String solicitud = guardado.get("solicitudFotoRegistro");
        if (foto == null || solicitud == null) {
            alta.setValue(UiState.error("Selecciona tu fotografía del dispositivo para completar el registro.")); return;
        }
        final long version = ++generacion;
        alta.setValue(UiState.loading());
        acceso.registrarConFoto(borrador, contrasena, Uri.parse(foto), solicitud, new ResultCallback<Cuenta>() {
            @Override
            public void onExito(@NonNull Cuenta datos) {
                if (version == generacion) alta.setValue(UiState.success(datos));
            }

            @Override
            public void onError(@NonNull String mensaje) {
                if (version == generacion) alta.setValue(UiState.error(mensaje));
            }
        });
    }

    /** Deja el alta en blanco, para que volver a la pantalla no la repita. */
    public void limpiarAlta() {
        generacion++;
        alta.setValue(null);
        guardado.set("fotoRegistro", null);
        guardado.set("solicitudFotoRegistro", null);
        guardado.set("fechaNacimientoRegistro", null);
    }
    @Override protected void onCleared() { generacion++; super.onCleared(); }
}
