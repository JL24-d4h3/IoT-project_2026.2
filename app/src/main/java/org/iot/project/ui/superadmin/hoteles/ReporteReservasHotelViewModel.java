package org.iot.project.ui.superadmin.hoteles;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModel;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.iot.project.core.ResultCallback;
import org.iot.project.core.SessionManager;
import org.iot.project.core.UiState;
import org.iot.project.data.firebase.FirebaseReportesHotelesRepository;
import org.iot.project.data.repository.ReportesHotelesRepository;
import org.iot.project.models.Booking;
import org.iot.project.models.Cuenta;
import org.iot.project.models.Periodicidad;
import org.iot.project.models.ReporteReservasHotel;
import org.iot.project.models.Role;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Carga independiente de la ficha para que un error de reservas no bloquee asignación o publicación. */
public final class ReporteReservasHotelViewModel extends ViewModel {
    interface Sesion {
        LiveData<Cuenta> cambios();
        @Nullable String uid();
    }

    private final ReportesHotelesRepository repositorio;
    private final Sesion sesion;
    private final MutableLiveData<UiState<ReporteReservasHotel>> contenido = new MutableLiveData<>(UiState.loading());
    private final Observer<Cuenta> observador = cuenta -> revisarSesion();
    private Periodicidad periodicidad = Periodicidad.MES;
    private List<Booking> reservas = Collections.emptyList();
    @Nullable private String hotelId;
    @Nullable private String uid;
    private boolean visible;
    private boolean cargando;
    private boolean recibido;
    private long generacion;

    public ReporteReservasHotelViewModel() {
        this(new FirebaseReportesHotelesRepository(), new Sesion() {
            @Override public LiveData<Cuenta> cambios() { return SessionManager.sesion(); }
            @Override public String uid() {
                FirebaseUser actual = FirebaseAuth.getInstance().getCurrentUser();
                return actual != null && actual.getUid().equals(SessionManager.getIdentidadId())
                        && SessionManager.getRolActivo() == Role.SUPERADMIN ? actual.getUid() : null;
            }
        });
    }

    ReporteReservasHotelViewModel(ReportesHotelesRepository repositorio, Sesion sesion) {
        this.repositorio = repositorio;
        this.sesion = sesion;
        sesion.cambios().observeForever(observador);
    }

    public LiveData<UiState<ReporteReservasHotel>> getContenido() { return contenido; }
    public Periodicidad getPeriodicidad() { return periodicidad; }

    public void abrir(@NonNull String hotelId) {
        if (!hotelId.equals(this.hotelId)) {
            this.hotelId = hotelId;
            invalidar();
            recibido = false;
            reservas = Collections.emptyList();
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
        invalidar();
    }

    private void revisarSesion() {
        String actual = sesion.uid();
        if (Objects.equals(uid, actual)) return;
        uid = actual;
        invalidar();
        recibido = false;
        reservas = Collections.emptyList();
        contenido.setValue(UiState.loading());
        if (visible) cargar();
    }

    public void actualizar() {
        if (!cargando) cargar();
    }

    public void elegir(@NonNull Periodicidad periodicidad) {
        if (this.periodicidad == periodicidad) return;
        this.periodicidad = periodicidad;
        if (recibido && uid != null && uid.equals(sesion.uid())) publicar();
    }

    private void cargar() {
        if (!visible || cargando || hotelId == null) return;
        String cuenta = sesion.uid();
        if (cuenta == null) {
            contenido.setValue(UiState.error("Inicia sesión como superadministrador para consultar el reporte."));
            return;
        }
        uid = cuenta;
        String hotel = hotelId;
        long solicitud = ++generacion;
        cargando = true;
        recibido = false;
        contenido.setValue(UiState.loading());
        repositorio.reservas(hotel, new ResultCallback<List<Booking>>() {
            @Override public void onExito(@NonNull List<Booking> datos) {
                if (!vigente(solicitud, cuenta, hotel)) return;
                cargando = false;
                reservas = new ArrayList<>(datos);
                recibido = true;
                publicar();
            }
            @Override public void onError(@NonNull String mensaje) {
                if (!vigente(solicitud, cuenta, hotel)) return;
                cargando = false;
                contenido.setValue(UiState.error(mensaje));
            }
        });
    }

    private void publicar() {
        try {
            contenido.setValue(UiState.success(ReporteReservasHotel.calcular(hotelId, periodicidad, reservas)));
        } catch (IllegalArgumentException fallo) {
            recibido = false;
            contenido.setValue(UiState.error("No pudimos calcular un reporte válido para este hotel."));
        }
    }

    private boolean vigente(long solicitud, String cuenta, String hotel) {
        return visible && solicitud == generacion && cuenta.equals(uid)
                && cuenta.equals(sesion.uid()) && hotel.equals(hotelId);
    }

    private void invalidar() { generacion++; cargando = false; }

    @Override protected void onCleared() {
        visible = false;
        invalidar();
        sesion.cambios().removeObserver(observador);
    }
}
