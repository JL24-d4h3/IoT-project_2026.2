package org.iot.project.models;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

public class ReporteReservasHotelTest {
    @Test
    public void cuentaTodosLosEstadosSinSumarPendientesOCanceladasComoVentas() {
        ReporteReservasHotel reporte = ReporteReservasHotel.calcular("hotel-a", Periodicidad.MES,
                Arrays.asList(reserva("1", "hotel-a", BookingStatus.PENDIENTE, "2026-01-01", 2, 500),
                        reserva("2", "hotel-a", BookingStatus.CANCELADA, "2026-01-02", 2, 500),
                        reserva("3", "hotel-a", BookingStatus.CONFIRMADA, "2026-01-03", 2, 100),
                        reserva("4", "hotel-a", BookingStatus.ACTIVA, "2026-01-04", 3, 100),
                        reserva("5", "hotel-a", BookingStatus.FINALIZADA, "2026-01-05", 1, 100)));
        assertEquals(5, reporte.totalReservas);
        for (BookingStatus estado : BookingStatus.values()) assertEquals(1, reporte.cantidad(estado));
        assertEquals(600d, reporte.monto, 0d);
        assertEquals(1, reporte.periodos.size());
        assertEquals(3, reporte.periodos.get(0).getReservas());
        assertEquals(6, reporte.periodos.get(0).getNoches());
        assertEquals(600d, reporte.periodos.get(0).getMonto(), 0d);
    }

    @Test
    public void nuncaMezclaDatosDeOtroHotelAunqueProvenganDeUnaConsultaIncorrecta() {
        assertThrows(IllegalArgumentException.class, () -> ReporteReservasHotel.calcular(
                "hotel-a", Periodicidad.MES, Arrays.asList(
                        reserva("1", "hotel-a", BookingStatus.ACTIVA, "2026-01-01", 1, 100),
                        reserva("2", "hotel-b", BookingStatus.ACTIVA, "2026-01-01", 1, 900))));
    }

    @Test
    public void agrupaPorEntradaInclusoSiUnaEstadiaCruzaElAnioSinDuplicarImportes() {
        Booking diciembre = reserva("1", "hotel-a", BookingStatus.FINALIZADA, "2025-12-30", 4, 100);
        Booking enero = reserva("2", "hotel-a", BookingStatus.CONFIRMADA, "2026-01-02", 2, 100);
        ReporteReservasHotel mensual = ReporteReservasHotel.calcular(
                "hotel-a", Periodicidad.MES, Arrays.asList(diciembre, enero));
        ReporteReservasHotel anual = ReporteReservasHotel.calcular(
                "hotel-a", Periodicidad.ANIO, Arrays.asList(diciembre, enero));
        assertEquals(LocalDate.of(2026, 1, 1), mensual.periodos.get(0).getInicio());
        assertEquals(LocalDate.of(2025, 12, 1), mensual.periodos.get(1).getInicio());
        assertEquals(400d, mensual.periodos.get(1).getMonto(), 0d);
        assertEquals(400d, anual.periodos.get(1).getMonto(), 0d);
        assertEquals(mensual.monto, anual.monto, 0d);
        assertEquals(600d, anual.monto, 0d);
    }

    @Test
    public void usaServiciosYCargosContratadosSinLeerLosPreciosActualesDelCatalogo() {
        Booking booking = reserva("1", "hotel-a", BookingStatus.FINALIZADA, "2026-02-01", 2, 100);
        booking.addServicioAdicional(HotelService.adicional("hotel-a", "servicio-demo", 25d));
        booking.addCargo(new Charge(35d, "Consumo", "Consumo contratado"));
        ReporteReservasHotel reporte = ReporteReservasHotel.calcular(
                "hotel-a", Periodicidad.DIA, Collections.singletonList(booking));
        assertEquals(260d, reporte.monto, 0d);
        assertEquals(260d, reporte.periodos.get(0).getMonto(), 0d);
    }

    @Test
    public void hotelSinReservasEsUnReporteValidoConCeros() {
        ReporteReservasHotel reporte = ReporteReservasHotel.calcular(
                "hotel-a", Periodicidad.MES, Collections.emptyList());
        assertEquals(0, reporte.totalReservas);
        assertEquals(0d, reporte.monto, 0d);
        assertTrue(reporte.periodos.isEmpty());
        assertEquals(0, reporte.cantidad(BookingStatus.CANCELADA));
    }

    @Test
    public void importesInvalidosNoSePresentanComoReporteCorrecto() {
        assertThrows(IllegalArgumentException.class, () -> ReporteReservasHotel.calcular(
                "hotel-a", Periodicidad.MES, Collections.singletonList(
                        reserva("1", "hotel-a", BookingStatus.ACTIVA, "2026-01-01", 1, Double.NaN))));
    }

    private static Booking reserva(String id, String hotel, BookingStatus estado,
                                   String fecha, int noches, double precio) {
        LocalDate entrada = LocalDate.parse(fecha);
        return new Booking(id, "RES-" + id, hotel, "room-1", "cliente-demo", entrada,
                entrada.plusDays(noches), 1, precio, estado);
    }
}
