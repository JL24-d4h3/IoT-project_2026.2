package org.iot.project.data.repository;

import androidx.annotation.NonNull;

import org.iot.project.core.ResultCallback;
import org.iot.project.models.Driver;
import org.iot.project.models.OfertaDeTaxi;
import org.iot.project.models.PerfilTaxista;
import org.iot.project.models.TaxiService;

import java.util.List;

/**
 * Acceso al modulo de taxi al aeropuerto.
 *
 * <p>Este es el servicio que RC-019 a RC-022 marcan como susceptible de caerse:
 * cuando no responde, la aplicacion debe informarlo <em>sin romper</em> el
 * resto. Reservas y hoteles siguen funcionando.
 */
public interface TaxiRepository {

    interface Suscripcion {
        void cerrar();
    }

    /** Actualizaciones del historial mientras la pantalla está visible. */
    default Suscripcion escucharHistorial(@NonNull String clienteId,
                                          @NonNull ResultCallback<List<TaxiService>> callback) {
        historial(clienteId, callback);
        return () -> { };
    }

    /** Registra, una sola vez, el aviso del último estado real de un traslado propio. */
    default void sincronizarAvisoEstado(@NonNull String taxiId, @NonNull ResultCallback<Boolean> callback) {
        callback.onExito(false);
    }

    /** Servicio en curso del cliente, o error si no tiene ninguno. */
    void servicioActivo(@NonNull String clienteId, @NonNull ResultCallback<TaxiService> callback);

    void historial(@NonNull String clienteId, @NonNull ResultCallback<List<TaxiService>> callback);

    /** RF-100: consulta de lectura, limitada a una reserva del hotel administrado. */
    default void serviciosDeReserva(@NonNull String hotelId, @NonNull String bookingId,
                                     @NonNull ResultCallback<List<TaxiService>> callback) {
        callback.onError("La consulta del traslado de esta reserva no está disponible.");
    }

    /** El seguimiento se mantiene exclusivamente mientras su pantalla conserva la suscripción. */
    default Suscripcion escucharServiciosDeReserva(@NonNull String hotelId, @NonNull String bookingId,
                                                    @NonNull ResultCallback<List<TaxiService>> callback) {
        serviciosDeReserva(hotelId, bookingId, callback);
        return () -> { };
    }

    void solicitar(@NonNull TaxiService solicitud, @NonNull ResultCallback<TaxiService> callback);

    void obtener(@NonNull String taxiId, @NonNull ResultCallback<TaxiService> callback);

    /** El cliente retira su solicitud antes de que un taxista la acepte. */
    default void cancelar(@NonNull String taxiId, @NonNull ResultCallback<TaxiService> callback) {
        callback.onError("La cancelación no está disponible en este proveedor de taxis.");
    }

    /** Borra una solicitud local que nunca llegó a confirmarse en el servidor. */
    default void descartarSolicitudLocal(@NonNull String taxiId,
                                         @NonNull ResultCallback<TaxiService> callback) {
        callback.onError("No se puede descartar esta solicitud.");
    }

    /** Solo tras finalizar. Escala 1 a 10. */
    void calificar(@NonNull String taxiId, float rating, @NonNull ResultCallback<TaxiService> callback);

    // ------------------------------------------------------------------
    //  Lado del conductor (RF-085 a RF-111)
    // ------------------------------------------------------------------

    /** RF-096: el perfil del conductor: su vehiculo, su nota y sus servicios. */
    void perfilDe(@NonNull String conductorId, @NonNull ResultCallback<Driver> callback);

    /** Reporte manual de una posición obtenida del dispositivo, nunca simulada. */
    default void actualizarUbicacion(@NonNull String conductorId, double latitud, double longitud,
                                      @NonNull ResultCallback<Driver> callback) {
        callback.onError("El reporte de ubicación no está disponible en este proveedor de taxis.");
    }

    /** Edita nombres, contacto, domicilio, placa y, opcionalmente, la contraseña propia. */
    default void actualizarPerfilConductor(@NonNull String conductorId,
                                            @NonNull PerfilTaxista datos,
                                            @NonNull ResultCallback<Driver> callback) {
        callback.onError("La edición del perfil del conductor no está disponible en este proveedor de taxis.");
    }

    /** RF-088, RF-089: solicitudes que este conductor puede atender, por cercania. */
    void disponibles(@NonNull String conductorId,
                     @NonNull ResultCallback<List<OfertaDeTaxi>> callback);

    /** RF-097: los servicios en curso de este conductor (ninguno, o uno). */
    void serviciosEnCursoDe(@NonNull String conductorId,
                            @NonNull ResultCallback<List<TaxiService>> callback);

    /** RF-090, RF-091, RF-092, RF-107: aceptar un pedido. */
    void aceptar(@NonNull String taxiId, @NonNull String conductorId,
                 @NonNull ResultCallback<TaxiService> callback);

    /** RF-108, RF-109: avanzar el servicio. Nunca a FINALIZADO (RF-110). */
    void avanzarComoConductor(@NonNull String taxiId, @NonNull String conductorId,
                              @NonNull ResultCallback<TaxiService> callback);

    /** El conductor asignado libera el servicio antes de iniciar el recorrido. */
    default void cancelarComoConductor(@NonNull String taxiId, @NonNull String conductorId,
                                       @NonNull ResultCallback<TaxiService> callback) {
        callback.onError("La cancelación del conductor no está disponible en este proveedor de taxis.");
    }

    /** RF-102, RF-103, RF-104, RF-110: cerrar el servicio validando el codigo. */
    void validarCodigo(@NonNull String taxiId, @NonNull String conductorId,
                       @NonNull String codigo, @NonNull ResultCallback<TaxiService> callback);
}
