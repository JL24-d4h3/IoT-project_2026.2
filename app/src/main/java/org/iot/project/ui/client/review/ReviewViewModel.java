package org.iot.project.ui.client.review;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import org.iot.project.core.ResultCallback;
import org.iot.project.core.ServiceLocator;
import org.iot.project.core.SessionManager;
import org.iot.project.core.UiState;
import org.iot.project.models.Booking;
import org.iot.project.models.Review;
import org.iot.project.models.BookingStatus;
import org.iot.project.models.Role;

import java.util.Objects;

/**
 * Estado de la valoración de una estadía (RF-080, §22).
 *
 * <p>La escala es de 1 a 10 y el repositorio la vuelve a comprobar: es una regla
 * del sistema (§10, regla 9), no una preferencia de esta pantalla.
 */
public class ReviewViewModel extends ViewModel {

    private final MutableLiveData<UiState<Booking>> reserva = new MutableLiveData<>();
    private final MutableLiveData<UiState<Review>> envio = new MutableLiveData<>();

    private String bookingId;
    private String uid;
    private long generacion;
    private boolean enviando;

    public LiveData<UiState<Booking>> getReserva() {
        return reserva;
    }

    public LiveData<UiState<Review>> getEnvio() {
        return envio;
    }

    public void cargar(@NonNull String bookingId) {
        if (bookingId.equals(this.bookingId) && Objects.equals(uid, SessionManager.getUsuarioId())
                && reserva.getValue() != null
                && reserva.getValue().isSuccess()) {
            return;
        }
        this.bookingId = bookingId;
        recargar();
    }

    public void recargar() {
        if (bookingId == null || enviando) {
            return;
        }
        uid = SessionManager.getUsuarioId();
        long solicitud = ++generacion;
        String cuenta = uid;
        if (cuenta == null || SessionManager.getRolActivo() != Role.CLIENTE) {
            reserva.setValue(UiState.error("Inicia sesión como cliente para valorar tu estadía."));
            return;
        }
        reserva.setValue(UiState.loading());
        ServiceLocator.reservas().obtener(bookingId, new ResultCallback<Booking>() {
            @Override
            public void onExito(@NonNull Booking datos) {
                if (!vigente(cuenta, solicitud)) return;
                if (!cuenta.equals(datos.getClienteId()) || datos.getEstado() != BookingStatus.FINALIZADA) {
                    reserva.setValue(UiState.error("Solo puedes valorar una estadía tuya que haya finalizado."));
                    return;
                }
                reserva.setValue(UiState.success(datos));
            }

            @Override
            public void onError(@NonNull String mensaje) {
                if (vigente(cuenta, solicitud)) reserva.setValue(UiState.error(mensaje));
            }
        });
    }

    public void valorar(float rating, @NonNull String comentario) {
        UiState<Booking> actual = reserva.getValue();
        if (bookingId == null || enviando || actual == null || !actual.isSuccess()
                || !Objects.equals(uid, SessionManager.getUsuarioId())
                || SessionManager.getRolActivo() != Role.CLIENTE) {
            return;
        }
        enviando = true;
        String cuenta = uid;
        long solicitud = generacion;
        envio.setValue(UiState.loading());
        ServiceLocator.reservas().valorar(bookingId, rating, comentario,
                new ResultCallback<Review>() {
                    @Override
                    public void onExito(@NonNull Review datos) {
                        if (!vigente(cuenta, solicitud)) return;
                        enviando = false;
                        envio.setValue(UiState.success(datos));
                    }

                    @Override
                    public void onError(@NonNull String mensaje) {
                        if (!vigente(cuenta, solicitud)) return;
                        enviando = false;
                        envio.setValue(UiState.error(mensaje));
                    }
                });
    }

    public void limpiarEnvio() {
        if (!enviando) envio.setValue(null);
    }

    private boolean vigente(String cuenta, long solicitud) {
        return solicitud == generacion && Objects.equals(uid, cuenta)
                && cuenta.equals(SessionManager.getUsuarioId()) && SessionManager.getRolActivo() == Role.CLIENTE;
    }

    @Override protected void onCleared() {
        generacion++;
        super.onCleared();
    }
}
