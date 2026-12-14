package org.iot.project.ui.client.hoteldetail;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import org.iot.project.core.ResultCallback;
import org.iot.project.core.ServiceLocator;
import org.iot.project.core.UiState;
import org.iot.project.models.Hotel;
import org.iot.project.models.Review;
import org.iot.project.models.Room;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Ficha revalidada contra el servidor cada vez que vuelve a estar visible. */
public class HotelDetailViewModel extends ViewModel {
    private final MutableLiveData<UiState<Hotel>> hotel = new MutableLiveData<>();
    private final MutableLiveData<UiState<List<Room>>> habitaciones = new MutableLiveData<>();
    private final MutableLiveData<UiState<List<Review>>> resenas = new MutableLiveData<>();
    private final MutableLiveData<Boolean> esFavorito = new MutableLiveData<>(false);
    private String hotelId;
    private int generacion;
    private boolean cargando;
    @Nullable private LocalDate fechaEntrada;
    @Nullable private LocalDate fechaSalida;
    private int adultos = 1;
    private int ninos;

    public LiveData<UiState<Hotel>> getHotel() { return hotel; }
    public LiveData<UiState<List<Room>>> getHabitaciones() { return habitaciones; }
    public LiveData<UiState<List<Review>>> getResenas() { return resenas; }
    public LiveData<Boolean> getEsFavorito() { return esFavorito; }

    /** onResume inicia la carga; onViewCreated solo monta los observadores. */
    public void cargar(@NonNull String id) {
        cargar(id, null, null, 1, 0);
    }

    /**
     * La ficha revalida el inventario para las fechas y huéspedes de la
     * búsqueda. Sin fechas se muestra el inventario habilitado, pero siempre
     * se descartan las habitaciones que no admiten al grupo.
     */
    public void cargar(@NonNull String id, @Nullable LocalDate entrada, @Nullable LocalDate salida,
                       int adultos, int ninos) {
        boolean distintoHotel = !id.equals(hotelId);
        boolean cambio = distintoHotel
                || !Objects.equals(entrada, fechaEntrada)
                || !Objects.equals(salida, fechaSalida)
                || adultos != this.adultos || ninos != this.ninos;
        if (cambio) {
            suspender();
            hotelId = id;
            fechaEntrada = entrada;
            fechaSalida = salida;
            this.adultos = Math.max(1, adultos);
            this.ninos = Math.max(0, ninos);
            if (distintoHotel) esFavorito.setValue(false);
        }
        recargar();
    }

    public void recargar() {
        if (hotelId == null || cargando) return;
        cargando = true;
        int solicitud = ++generacion;
        hotel.setValue(UiState.loading());
        habitaciones.setValue(UiState.loading());
        resenas.setValue(UiState.loading());
        ServiceLocator.hoteles().obtener(hotelId, new ResultCallback<Hotel>() {
            @Override
            public void onExito(@NonNull Hotel datos) {
                if (solicitud != generacion) return;
                cargando = false;
                hotel.setValue(UiState.success(datos));
                cargarHabitaciones(solicitud, datos);
                cargarResenas(solicitud);
            }

            @Override
            public void onError(@NonNull String mensaje) {
                if (solicitud != generacion) return;
                cargando = false;
                hotel.setValue(UiState.error(mensaje));
                habitaciones.setValue(UiState.error(mensaje));
                resenas.setValue(UiState.error(mensaje));
            }
        });
    }

    private void cargarHabitaciones(int solicitud, @NonNull Hotel datos) {
        if (fechaEntrada == null || fechaSalida == null) {
            publicarHabitaciones(solicitud, datos.getHabitaciones());
            return;
        }
        ServiceLocator.hoteles().habitacionesDisponibles(hotelId, fechaEntrada, fechaSalida,
                new ResultCallback<List<Room>>() {
                    @Override
                    public void onExito(@NonNull List<Room> libres) {
                        if (solicitud != generacion) return;
                        publicarHabitaciones(solicitud, libres);
                    }

                    @Override
                    public void onError(@NonNull String mensaje) {
                        if (solicitud != generacion) return;
                        habitaciones.setValue(UiState.error(mensaje));
                    }
                });
    }

    private void publicarHabitaciones(int solicitud, @NonNull List<Room> habitacionesHotel) {
        if (solicitud != generacion) return;
        List<Room> disponibles = new ArrayList<>();
        for (Room habitacion : habitacionesHotel) {
            if (habitacion.isDisponible() && cabe(habitacion)) disponibles.add(habitacion);
        }
        disponibles.sort(Comparator.comparingDouble(Room::getPrecioNoche));
        habitaciones.setValue(disponibles.isEmpty()
                ? UiState.empty() : UiState.success(disponibles));
    }

    private boolean cabe(@NonNull Room habitacion) {
        return habitacion.getCapacidadAdultos() >= adultos
                && habitacion.getCapacidadTotal() >= adultos + ninos;
    }

    public void suspender() {
        generacion++;
        cargando = false;
    }

    @Override
    protected void onCleared() {
        suspender();
    }

    private void cargarResenas(int solicitud) {
        ServiceLocator.hoteles().resenas(hotelId, new ResultCallback<List<Review>>() {
            @Override
            public void onExito(@NonNull List<Review> datos) {
                if (solicitud != generacion) return;
                UiState<Hotel> actual = hotel.getValue();
                if (actual != null && actual.isSuccess()) {
                    Hotel ficha = actual.requireData();
                    double suma = 0;
                    for (Review resena : datos) suma += resena.getRating();
                    ficha.setNumReviews(datos.size());
                    if (!datos.isEmpty()) ficha.setRating((float) (suma / datos.size()));
                    hotel.setValue(UiState.success(ficha));
                }
                resenas.setValue(datos.isEmpty() ? UiState.empty() : UiState.success(datos));
            }

            @Override
            public void onError(@NonNull String mensaje) {
                if (solicitud == generacion) resenas.setValue(UiState.error(mensaje));
            }
        });
    }

    public void alternarFavorito() {
        esFavorito.setValue(!Boolean.TRUE.equals(esFavorito.getValue()));
    }
}
