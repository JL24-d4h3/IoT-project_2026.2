package org.iot.project.models;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Cálculo por hotel con todos los estados y el mismo criterio de ventas que el panel del hotel. */
public final class ReporteReservasHotel {
    @NonNull public final String hotelId;
    @NonNull public final Periodicidad periodicidad;
    @NonNull public final List<PeriodoDeVentas> periodos;
    @NonNull public final Map<BookingStatus, Integer> porEstado;
    public final int totalReservas;
    public final double monto;

    private ReporteReservasHotel(String hotelId, Periodicidad periodicidad,
                                 List<PeriodoDeVentas> periodos, Map<BookingStatus, Integer> estados,
                                 int totalReservas, double monto) {
        this.hotelId = hotelId;
        this.periodicidad = periodicidad;
        this.periodos = Collections.unmodifiableList(new ArrayList<>(periodos));
        this.porEstado = Collections.unmodifiableMap(new EnumMap<>(estados));
        this.totalReservas = totalReservas;
        this.monto = monto;
    }

    @NonNull
    public static ReporteReservasHotel calcular(@NonNull String hotelId,
                                                @NonNull Periodicidad periodicidad,
                                                @NonNull List<Booking> reservas) {
        if (hotelId.trim().isEmpty()) throw new IllegalArgumentException("Hotel requerido.");
        Map<BookingStatus, Integer> estados = new EnumMap<>(BookingStatus.class);
        for (BookingStatus estado : BookingStatus.values()) estados.put(estado, 0);
        List<Booking> ventas = new ArrayList<>();
        double monto = 0d;
        for (Booking reserva : reservas) {
            if (!hotelId.equals(reserva.getHotelId())) {
                throw new IllegalArgumentException("El reporte no puede mezclar hoteles.");
            }
            BookingStatus estado = reserva.getEstado();
            estados.put(estado, estados.get(estado) + 1);
            if (estado == BookingStatus.CONFIRMADA || estado == BookingStatus.ACTIVA
                    || estado == BookingStatus.FINALIZADA) {
                if (!Double.isFinite(reserva.getTotal()) || reserva.getTotal() < 0) {
                    throw new IllegalArgumentException("La reserva tiene un importe inválido.");
                }
                ventas.add(reserva);
                monto += reserva.getTotal();
                if (!Double.isFinite(monto)) throw new IllegalArgumentException("El total no es válido.");
            }
        }
        return new ReporteReservasHotel(hotelId, periodicidad,
                PeriodoDeVentas.agrupar(periodicidad, ventas), estados, reservas.size(), monto);
    }

    public int cantidad(@NonNull BookingStatus estado) { return porEstado.get(estado); }
}
