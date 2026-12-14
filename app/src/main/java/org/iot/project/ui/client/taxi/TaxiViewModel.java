package org.iot.project.ui.client.taxi;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import org.iot.project.core.ResultCallback;
import org.iot.project.core.ServiceLocator;
import org.iot.project.core.SessionManager;
import org.iot.project.core.UiState;
import org.iot.project.data.repository.TaxiRepository;
import org.iot.project.models.Booking;
import org.iot.project.models.BookingStatus;
import org.iot.project.models.Hotel;
import org.iot.project.models.Role;
import org.iot.project.models.TaxiService;
import org.iot.project.models.ZonaAeropuerto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Solicitud y seguimiento del taxi, conservando el borrador durante una recreación. */
public class TaxiViewModel extends ViewModel {

    private static final String ESTADO_INICIAL_DESTINO = "Aeropuerto";

    public static final class Estado {
        @Nullable public final TaxiService activo;
        /** Viaje que se muestra en detalle; puede estar finalizado sin ser un activo. */
        @Nullable public final TaxiService principal;
        @NonNull public final List<TaxiService> anteriores;
        @NonNull public final List<TaxiService> pendientesEnvio;

        Estado(@Nullable TaxiService activo, @NonNull List<TaxiService> anteriores) {
            this(activo, anteriores, new ArrayList<>());
        }

        Estado(@Nullable TaxiService activo, @NonNull List<TaxiService> anteriores,
               @NonNull List<TaxiService> pendientesEnvio) {
            this(activo, anteriores, pendientesEnvio, activo);
        }

        Estado(@Nullable TaxiService activo, @NonNull List<TaxiService> anteriores,
               @NonNull List<TaxiService> pendientesEnvio, @Nullable TaxiService principal) {
            this.activo = activo;
            this.principal = principal;
            this.anteriores = anteriores;
            this.pendientesEnvio = pendientesEnvio;
        }

        public boolean tieneActivo() { return activo != null; }
        public boolean tienePrincipal() { return principal != null; }
    }

    private final SavedStateHandle guardado;
    private final MutableLiveData<UiState<Estado>> contenido = new MutableLiveData<>();
    private final MutableLiveData<UiState<List<Booking>>> reservas = new MutableLiveData<>();
    private final MutableLiveData<UiState<Hotel>> hotelElegido = new MutableLiveData<>();
    private final MutableLiveData<UiState<TaxiService>> solicitud = new MutableLiveData<>();
    private final MutableLiveData<UiState<TaxiService>> cancelacion = new MutableLiveData<>();
    private final List<Booking> todasLasReservas = new ArrayList<>();
    private final Set<String> reservasConTaxi = new HashSet<>();
    @Nullable private Booking reserva;
    @Nullable private Hotel hotel;
    @Nullable private String cuentaId;
    @Nullable private TaxiRepository.Suscripcion suscripcion;
    private long generacion;
    private long consultaHotel;
    private long consultaReservas;
    private boolean visible;
    private boolean enviando;
    @Nullable private String solicitudPendienteId;
    @Nullable private String servicioEnfocadoId;
    private final Set<String> valorando = new HashSet<>();
    @Nullable private String cancelandoId;

    public TaxiViewModel(@NonNull SavedStateHandle guardado) {
        this.guardado = guardado;
    }

    public LiveData<UiState<Estado>> getContenido() { return contenido; }
    public LiveData<UiState<List<Booking>>> getReservas() { return reservas; }
    public LiveData<UiState<Hotel>> getHotelElegido() { return hotelElegido; }
    public LiveData<UiState<TaxiService>> getSolicitud() { return solicitud; }
    public LiveData<UiState<TaxiService>> getCancelacion() { return cancelacion; }
    public boolean isCancelando() { return cancelandoId != null; }
    @Nullable public Booking getReservaElegida() { return reserva; }
    public boolean isEnviando() { return enviando; }
    @Nullable public String getSolicitudPendienteId() { return solicitudPendienteId; }

    public void cargar() {
        String uid = SessionManager.getUsuarioId();
        if (uid == null || SessionManager.getRolActivo() != Role.CLIENTE) {
            detenerSeguimiento();
            contenido.setValue(UiState.error("Inicia sesión como cliente para pedir un taxi."));
            return;
        }
        if (!uid.equals(cuentaId)) {
            boolean estabaVisible = visible;
            detenerSeguimiento();
            visible = estabaVisible;
            cuentaId = uid;
            generacion++;
            consultaHotel++;
            consultaReservas++;
            reserva = null;
            hotel = null;
            enviando = false;
            solicitudPendienteId = null;
            valorando.clear();
            cancelandoId = null;
            cancelacion.setValue(null);
            todasLasReservas.clear();
            reservasConTaxi.clear();
            contenido.setValue(UiState.loading());
            hotelElegido.setValue(null);
            solicitud.setValue(null);
            if (!uid.equals(guardado.get("taxiUid"))) {
                limpiarBorrador();
                guardado.set("taxiUid", uid);
            }
            servicioEnfocadoId = guardado.get("taxiServicioEnfocado");
        }
        cargarReservas();
    }

    public void iniciarSeguimiento() {
        visible = true;
        cargar();
        if (!visible || cuentaId == null || suscripcion != null) return;
        final String uid = cuentaId;
        final long version = generacion;
        suscripcion = ServiceLocator.taxis().escucharHistorial(uid,
                new ResultCallback<List<TaxiService>>() {
                    @Override public void onExito(@NonNull List<TaxiService> datos) {
                        if (!visible || !vigente(uid, version)) return;
                        aplicarServicios(datos);
                    }
                    @Override public void onError(@NonNull String mensaje) {
                        if (visible && vigente(uid, version)) {
                            contenido.setValue(UiState.error(mensaje));
                        }
                    }
                });
    }

    public void detenerSeguimiento() {
        visible = false;
        if (suscripcion != null) {
            suscripcion.cerrar();
            suscripcion = null;
        }
    }

    public void refrescarEnSilencio() {
        cargar();
        if (suscripcion == null) iniciarSeguimiento();
    }

    private boolean vigente(String uid, long version) {
        return version == generacion && Objects.equals(cuentaId, uid)
                && uid.equals(SessionManager.getUsuarioId())
                && SessionManager.getRolActivo() == Role.CLIENTE;
    }

    private void cargarReservas() {
        if (cuentaId == null) return;
        String uid = cuentaId;
        long version = generacion;
        long consulta = ++consultaReservas;
        reservas.setValue(UiState.loading());
        ServiceLocator.reservas().reservasDe(uid, new ResultCallback<List<Booking>>() {
            @Override public void onExito(@NonNull List<Booking> datos) {
                if (!vigente(uid, version) || consulta != consultaReservas) return;
                todasLasReservas.clear();
                for (Booking dato : datos) {
                    if (elegible(dato)) todasLasReservas.add(dato);
                }
                publicarReservas();
            }
            @Override public void onError(@NonNull String mensaje) {
                if (vigente(uid, version) && consulta == consultaReservas) {
                    reservas.setValue(UiState.error(mensaje));
                }
            }
        });
    }

    private static boolean elegible(Booking dato) {
        BookingStatus estado = dato.getEstado();
        return (estado == BookingStatus.CONFIRMADA || estado == BookingStatus.ACTIVA
                || estado == BookingStatus.FINALIZADA)
                && !dato.getFechaSalida().isBefore(LocalDate.now());
    }

    private void aplicarServicios(List<TaxiService> datos) {
        reservasConTaxi.clear();
        for (TaxiService taxi : datos) reservasConTaxi.add(taxi.getBookingId());
        contenido.setValue(UiState.success(separar(datos)));
        String elegidaId = guardado.get("taxiReservaId");
        if (elegidaId != null && reservasConTaxi.contains(elegidaId)
                && (enviando || isFormularioAbierto())) {
            for (TaxiService taxi : datos) {
                if (elegidaId.equals(taxi.getBookingId()) && taxi.getApiId() != null) {
                    enviando = false;
                    guardado.set("taxiFormulario", false);
                    solicitud.setValue(UiState.success(taxi));
                    break;
                }
            }
        }
        publicarReservas();
    }

    private void publicarReservas() {
        List<Booking> utiles = new ArrayList<>();
        for (Booking dato : todasLasReservas) {
            if (!reservasConTaxi.contains(dato.getId())) utiles.add(dato);
        }
        String elegidaId = guardado.get("taxiReservaId");
        Booking actualizada = null;
        for (Booking dato : utiles) {
            if (dato.getId().equals(elegidaId)) actualizada = dato;
        }
        if (actualizada != null) {
            if (reserva == null || !reserva.getId().equals(actualizada.getId())) {
                elegirReserva(actualizada);
            } else reserva = actualizada;
        } else if (!enviando) {
            reserva = null;
            hotel = null;
            consultaHotel++;
            hotelElegido.setValue(null);
        }
        reservas.setValue(utiles.isEmpty() ? UiState.empty() : UiState.success(utiles));
    }

    @NonNull private Estado separar(@NonNull List<TaxiService> datos) {
        return separarServicios(datos, servicioEnfocadoId);
    }

    @NonNull static Estado separarServicios(@NonNull List<TaxiService> datos,
                                            @Nullable String enfocadoId) {
        TaxiService activo = null;
        TaxiService terminado = null;
        TaxiService enfocado = null;
        for (TaxiService taxi : datos) {
            if (taxi.getApiId() == null) continue;
            if (!taxi.getEstado().isActive()
                    && (terminado == null || compararHorario(taxi, terminado) > 0)) terminado = taxi;
            if (taxi.getId().equals(enfocadoId)) enfocado = taxi;
            if (!taxi.getEstado().isActive() || taxi.getApiId() == null) continue;
            if (activo == null || taxi.getEstado().ordinal() > activo.getEstado().ordinal()
                    || (taxi.getEstado() == activo.getEstado()
                    && compararHorario(taxi, activo) < 0)) activo = taxi;
        }
        if (enfocado != null && enfocado.getEstado().isActive()) activo = enfocado;
        TaxiService principal = enfocado != null ? enfocado : activo != null ? activo : terminado;
        List<TaxiService> anteriores = new ArrayList<>();
        List<TaxiService> pendientes = new ArrayList<>();
        for (TaxiService taxi : datos) {
            if (taxi.getApiId() == null && taxi.getEstado().isActive()) pendientes.add(taxi);
            else if (taxi != activo) anteriores.add(taxi);
        }
        return new Estado(activo, anteriores, pendientes, principal);
    }

    /** Compara únicamente la programación conocida, sin inventar una hora de finalización. */
    private static int compararHorario(TaxiService primero, TaxiService segundo) {
        if (primero.getFecha() == null || segundo.getFecha() == null) return 0;
        int fechas = primero.getFecha().compareTo(segundo.getFecha());
        if (fechas != 0 || primero.getHora() == null || segundo.getHora() == null) return fechas;
        return primero.getHora().compareTo(segundo.getHora());
    }

    public void elegirReserva(@NonNull Booking elegida) {
        if (enviando || cuentaId == null || !elegible(elegida)) return;
        reserva = elegida;
        hotel = null;
        boolean misma = elegida.getId().equals(guardado.get("taxiReservaId"));
        guardado.set("taxiReservaId", elegida.getId());
        if (!misma) {
            guardado.set("taxiBorradorId", UUID.randomUUID().toString());
            guardado.set("taxiOrigen", "");
            guardado.remove("taxiDestino");
            guardado.set("taxiPasajeros", 1);
            guardado.set("taxiFecha", elegida.getFechaSalida().toEpochDay());
            LocalTime sugerida = LocalTime.of(9, 0);
            if (elegida.getFechaSalida().equals(LocalDate.now())
                    && !sugerida.isAfter(LocalTime.now())) {
                LocalDateTime siguiente = LocalDateTime.now().plusMinutes(15);
                sugerida = siguiente.toLocalDate().equals(LocalDate.now())
                        ? siguiente.toLocalTime().withSecond(0).withNano(0) : LocalTime.of(23, 59);
            }
            guardado.set("taxiHora", sugerida.toSecondOfDay());
        }
        String uid = cuentaId;
        long version = generacion;
        long consulta = ++consultaHotel;
        hotelElegido.setValue(UiState.loading());
        ServiceLocator.hoteles().obtenerDeReserva(elegida.getId(), new ResultCallback<Hotel>() {
            @Override public void onExito(@NonNull Hotel dato) {
                if (!vigente(uid, version) || consulta != consultaHotel) return;
                hotel = dato;
                if (getOrigen().isEmpty()) guardado.set("taxiOrigen", dato.getDireccion());
                hotelElegido.setValue(UiState.success(dato));
            }
            @Override public void onError(@NonNull String mensaje) {
                if (vigente(uid, version) && consulta == consultaHotel) {
                    hotelElegido.setValue(UiState.error(mensaje));
                }
            }
        });
    }

    public boolean puedeSolicitar() {
        return reserva != null && hotel != null && !enviando && esGratuito();
    }

    /** El traslado es un beneficio: solo se ofrece si la reserva alcanza el mínimo. */
    public boolean esGratuito() {
        return reserva != null && hotel != null
                && reserva.calificaParaTaxiGratuito(hotel.getMontoMinimoTaxi());
    }

    public void solicitar(@NonNull String origen, @NonNull String destino,
                          @NonNull LocalDate fecha, @NonNull LocalTime hora,
                          int pasajeros, boolean idaYVuelta) {
        if (enviando) return;
        if (reserva == null || hotel == null || enviando || cuentaId == null) {
            solicitud.setValue(UiState.error("Elige una reserva y espera a que cargue su hotel."));
            return;
        }
        if (!esGratuito()) {
            solicitud.setValue(UiState.error(
                    "Tu reserva no alcanza el monto mínimo del hotel, así que el traslado no está incluido."));
            return;
        }
        if (origen.trim().isEmpty() || destino.trim().isEmpty()
                || origen.trim().length() > 200 || destino.trim().length() > 200) {
            solicitud.setValue(UiState.error("Indica el recojo y el aeropuerto de destino (máximo 200 caracteres)."));
            return;
        }
        if (fecha.isBefore(reserva.getFechaEntrada()) || fecha.isAfter(reserva.getFechaSalida())
                || fecha.atTime(hora).isBefore(LocalDateTime.now())) {
            solicitud.setValue(UiState.error("Elige una fecha y hora futuras dentro de las fechas de tu reserva, incluido el día de salida."));
            return;
        }
        if (pasajeros < 1 || pasajeros > Math.min(6, reserva.getNumHuespedes())) {
            solicitud.setValue(UiState.error("Los pasajeros no pueden superar a los huéspedes de la reserva ni las seis plazas."));
            return;
        }
        guardarFormulario(origen, destino, fecha, hora, pasajeros, idaYVuelta);
        String borradorId = guardado.get("taxiBorradorId");
        if (borradorId == null) {
            borradorId = UUID.randomUUID().toString();
            guardado.set("taxiBorradorId", borradorId);
        }
        TaxiService borrador = new TaxiService(borradorId, "", reserva.getId(), cuentaId)
                .withRuta(origen.trim(), destino.trim())
                .withRecojo(hotel.getLatitud(), hotel.getLongitud())
                .withProgramacion(fecha, hora, idaYVuelta).withPasajeros(pasajeros)
                .withPrecio(0d);
        String uid = cuentaId;
        long version = generacion;
        solicitudPendienteId = null;
        enviando = true;
        solicitud.setValue(UiState.loading());
        ServiceLocator.taxis().solicitar(borrador, new ResultCallback<TaxiService>() {
            @Override public void onExito(@NonNull TaxiService dato) {
                if (!vigente(uid, version)) return;
                enviando = false;
                guardado.set("taxiFormulario", false);
                fijarEnfoque(dato.getId());
                publicarCon(dato);
                solicitud.setValue(UiState.success(dato));
            }
            @Override public void onError(@NonNull String mensaje) {
                if (!vigente(uid, version)) return;
                enviando = false;
                solicitud.setValue(UiState.error(mensaje));
                if (visible) reintentar();
            }
        });
    }

    /** Reutiliza el mismo documento; el repositorio decide si el POST es seguro. */
    /** Borra una solicitud local rechazada o que nunca llegó a enviarse. */
    public void descartarPendiente(@NonNull String taxiId) {
        if (enviando || cuentaId == null) return;
        UiState<Estado> actual = contenido.getValue();
        TaxiService pendiente = null;
        if (actual != null && actual.getData() != null) {
            for (TaxiService taxi : actual.getData().pendientesEnvio) {
                if (taxiId.equals(taxi.getId())) pendiente = taxi;
            }
        }
        if (pendiente == null || !cuentaId.equals(pendiente.getClienteId())) return;
        ServiceLocator.taxis().descartarSolicitudLocal(taxiId, new ResultCallback<TaxiService>() {
            @Override public void onExito(@NonNull TaxiService dato) {
                reintentar();
            }

            @Override public void onError(@NonNull String mensaje) {
                solicitud.setValue(UiState.error(mensaje));
            }
        });
    }

    public void reintentarSolicitud(@NonNull String taxiId) {
        if (enviando || cuentaId == null) return;
        UiState<Estado> actual = contenido.getValue();
        TaxiService pendiente = null;
        if (actual != null && actual.getData() != null) {
            for (TaxiService taxi : actual.getData().pendientesEnvio) {
                if (taxiId.equals(taxi.getId())) pendiente = taxi;
            }
        }
        if (pendiente == null || !cuentaId.equals(pendiente.getClienteId())) return;
        solicitudPendienteId = taxiId;
        if (!pendiente.puedeReintentarEnvioApi()) {
            solicitud.setValue(UiState.error("El envío anterior no está confirmado. Revisa el servicio en la web antes de solicitar otro."));
            return;
        }
        String uid = cuentaId;
        long version = generacion;
        enviando = true;
        solicitud.setValue(UiState.loading());
        ServiceLocator.taxis().solicitar(pendiente, new ResultCallback<TaxiService>() {
            @Override public void onExito(@NonNull TaxiService dato) {
                if (!vigente(uid, version)) return;
                enviando = false;
                fijarEnfoque(dato.getId());
                publicarCon(dato);
                solicitud.setValue(UiState.success(dato));
            }
            @Override public void onError(@NonNull String mensaje) {
                if (!vigente(uid, version)) return;
                enviando = false;
                solicitud.setValue(UiState.error(mensaje));
                if (visible) reintentar();
            }
        });
    }

    public void cancelar(@NonNull String taxiId) {
        if (cuentaId == null || isCancelando()) return;
        String uid = cuentaId;
        long version = generacion;
        cancelandoId = taxiId;
        cancelacion.setValue(UiState.loading());
        ServiceLocator.taxis().cancelar(taxiId, new ResultCallback<TaxiService>() {
            @Override public void onExito(@NonNull TaxiService dato) {
                if (!vigente(uid, version)) return;
                cancelandoId = null;
                fijarEnfoque(dato.getId());
                publicarCon(dato);
                cancelacion.setValue(UiState.success(dato));
            }
            @Override public void onError(@NonNull String mensaje) {
                if (!vigente(uid, version)) return;
                cancelandoId = null;
                cancelacion.setValue(UiState.error(mensaje));
                // Refresca si un conductor aceptó mientras se mostraba el diálogo.
                if (visible) reintentar();
            }
        });
    }

    public void consumirCancelacion() { if (!isCancelando()) cancelacion.setValue(null); }

    public void valorar(@NonNull String taxiId, float rating,
                        @NonNull ResultCallback<TaxiService> callback) {
        if (cuentaId == null) {
            callback.onError("Inicia sesión para valorar el traslado.");
            return;
        }
        if (!valorando.add(taxiId)) {
            callback.onError("La valoración se está guardando.");
            return;
        }
        String uid = cuentaId;
        long version = generacion;
        ServiceLocator.taxis().calificar(taxiId, rating, new ResultCallback<TaxiService>() {
            @Override public void onExito(@NonNull TaxiService dato) {
                if (!vigente(uid, version)) return;
                valorando.remove(taxiId);
                publicarCon(dato);
                callback.onExito(dato);
            }
            @Override public void onError(@NonNull String mensaje) {
                if (!vigente(uid, version)) return;
                valorando.remove(taxiId);
                callback.onError(mensaje);
            }
        });
    }

    private void publicarCon(TaxiService nuevo) {
        List<TaxiService> todos = new ArrayList<>();
        UiState<Estado> actual = contenido.getValue();
        if (actual != null && actual.getData() != null) {
            Estado datos = actual.getData();
            if (datos.activo != null && !datos.activo.getId().equals(nuevo.getId())) todos.add(datos.activo);
            for (TaxiService previo : datos.anteriores) {
                if (!previo.getId().equals(nuevo.getId())) todos.add(previo);
            }
            for (TaxiService previo : datos.pendientesEnvio) {
                if (!previo.getId().equals(nuevo.getId())) todos.add(previo);
            }
        }
        todos.add(nuevo);
        aplicarServicios(todos);
    }

    public void guardarFormulario(String origen, String destino, LocalDate fecha, LocalTime hora,
                                   int pasajeros, boolean idaYVuelta) {
        if (enviando) return;
        guardado.set("taxiOrigen", origen);
        // Editar otra opción mientras carga el hotel no debe fijar el texto provisional.
        if (hotel != null || !ESTADO_INICIAL_DESTINO.equals(destino)) {
            guardado.set("taxiDestino", destino);
        }
        guardado.set("taxiFecha", fecha.toEpochDay());
        guardado.set("taxiHora", hora.toSecondOfDay());
        guardado.set("taxiPasajeros", pasajeros);
        guardado.set("taxiVuelta", idaYVuelta);
    }

    public String getOrigen() { String valor = guardado.get("taxiOrigen"); return valor == null ? "" : valor; }
    /**
     * RT-011: propone el aeropuerto del hotel. Al solicitar, TaxiService resuelve
     * las coordenadas del nombre final, incluidas las ediciones del cliente.
     */
    public String getDestino() {
        String valor = guardado.get("taxiDestino");
        if (valor != null) return valor;
        return hotel != null ? ZonaAeropuerto.paraHotel(hotel) : ESTADO_INICIAL_DESTINO;
    }

    /** Ciudad del hotel que define la zona de funcionamiento del traslado. */
    @NonNull
    public String getZona() {
        return ZonaAeropuerto.zona(hotel);
    }
    public LocalDate getFecha() { Long valor = guardado.get("taxiFecha"); return valor == null ? LocalDate.now().plusDays(1) : LocalDate.ofEpochDay(valor); }
    public LocalTime getHora() { Integer valor = guardado.get("taxiHora"); return valor == null ? LocalTime.of(9, 0) : LocalTime.ofSecondOfDay(valor); }
    public int getPasajeros() { Integer valor = guardado.get("taxiPasajeros"); return valor == null ? 1 : valor; }
    public boolean isIdaYVuelta() { return Boolean.TRUE.equals(guardado.get("taxiVuelta")); }
    public boolean isFormularioAbierto() { return Boolean.TRUE.equals(guardado.get("taxiFormulario")); }
    public void setFormularioAbierto(boolean abierto) { if (!enviando) guardado.set("taxiFormulario", abierto); }
    public void consumirSolicitud() { if (!enviando) solicitud.setValue(null); }

    public void enfocarServicio(@NonNull String taxiId) {
        fijarEnfoque(taxiId);
        actualizarEnfoque();
    }

    public void mostrarServicioActivo() {
        servicioEnfocadoId = null;
        guardado.remove("taxiServicioEnfocado");
        actualizarEnfoque();
    }

    private void fijarEnfoque(@NonNull String taxiId) {
        servicioEnfocadoId = taxiId;
        guardado.set("taxiServicioEnfocado", taxiId);
    }

    private void actualizarEnfoque() {
        UiState<Estado> actual = contenido.getValue();
        if (actual == null || actual.getData() == null) return;
        List<TaxiService> datos = new ArrayList<>(actual.getData().anteriores);
        datos.addAll(actual.getData().pendientesEnvio);
        if (actual.getData().activo != null) datos.add(actual.getData().activo);
        contenido.setValue(UiState.success(separar(datos)));
    }

    private void limpiarBorrador() {
        for (String clave : new String[]{"taxiReservaId", "taxiBorradorId", "taxiOrigen", "taxiDestino",
                "taxiFecha", "taxiHora", "taxiPasajeros", "taxiVuelta", "taxiFormulario",
                "taxiServicioEnfocado"}) guardado.remove(clave);
    }

    public void reintentar() {
        detenerSeguimiento();
        iniciarSeguimiento();
    }

    @Override protected void onCleared() {
        detenerSeguimiento();
        generacion++;
        super.onCleared();
    }
}
