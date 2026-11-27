package org.iot.project.data.firebase;

import static org.junit.Assert.*;

import org.iot.project.models.Booking;
import org.iot.project.models.BookingStatus;
import org.iot.project.models.Review;
import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Validación del vínculo reserva-cliente-hotel y del conteo ante reintentos. */
public class ResenaHotelFirebaseTest {
    @Test public void documentoNuevoConservaIdentidadesYComentario() {
        Map<String, Object> datos = ResenaHotelFirebase.datos(resena("b1", 9), "cliente-1");
        Review recuperada = ResenaHotelFirebase.desde("b1", "hotel-1", datos);
        assertEquals("cliente-1", datos.get("clienteId"));
        assertEquals("hotel-1", datos.get("hotelId"));
        assertEquals("b1", datos.get("bookingId"));
        assertEquals(9f, recuperada.getRating(), 0);
        assertEquals("Una buena estadía", recuperada.getComentario());
    }

    @Test public void documentoAnteriorSinHotelIdExplicitoSigueVisible() {
        Map<String, Object> datos = datos();
        datos.remove("hotelId");
        assertEquals("hotel-1", ResenaHotelFirebase.desde("b1", "hotel-1", datos).getEntidadId());
        assertNull(ResenaHotelFirebase.desde("b1", "hotel-1", datos).getAutorFotoUrl());
    }

    @Test public void rechazaCruceDeHotelYDeReserva() {
        assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.desde("b1", "hotel-2", datos()));
        assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.desde("b2", "hotel-1", datos()));
        Map<String, Object> datos = datos();
        datos.put("hotelId", "hotel-otro");
        assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.desde("b1", "hotel-1", datos));
    }

    @Test public void rechazaNumerosNoFinitosFueraDeEscalaYFechaInvalida() {
        for (double valor : new double[]{Double.NaN, Double.POSITIVE_INFINITY, 0, 10.01}) {
            Map<String, Object> datos = datos();
            datos.put("rating", valor);
            assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.desde("b1", "hotel-1", datos));
        }
        Map<String, Object> datos = datos();
        datos.put("fecha", "2026-13-40");
        assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.desde("b1", "hotel-1", datos));
    }

    @Test public void formularioExigeTextoYEscalaSinTruncarComentarios() {
        assertEquals("Muy bien", ResenaHotelFirebase.validarPedido(8, "  Muy bien  "));
        assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.validarPedido(8, "  "));
        assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.validarPedido(8, "a".repeat(2001)));
        assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.validarPedido(Float.NaN, "Comentario"));
    }

    @Test public void soloEstadiaPropiaFinalizadaDelMismoHotel() {
        Booking reserva = reserva(BookingStatus.FINALIZADA);
        ResenaHotelFirebase.exigirReserva(reserva, "cliente-1", "hotel-1");
        assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.exigirReserva(reserva, "otro", "hotel-1"));
        assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.exigirReserva(reserva, "cliente-1", "hotel-2"));
        for (BookingStatus estado : BookingStatus.values()) {
            if (estado != BookingStatus.FINALIZADA) {
                assertThrows(IllegalArgumentException.class,
                        () -> ResenaHotelFirebase.exigirReserva(reserva(estado), "cliente-1", "hotel-1"));
            }
        }
    }

    @Test public void reintentarLaMismaReservaNoDuplicaPromedioNiCantidad() {
        Review primera = resena("b1", 10);
        Review segunda = resena("b2", 6);
        ResenaHotelFirebase.Resumen resumen = ResenaHotelFirebase.resumir(Arrays.asList(primera, segunda), primera);
        assertEquals(2, resumen.cantidad);
        assertEquals(16d, resumen.suma, 0);
        assertEquals(8d, resumen.promedio, 0);
    }

    @Test public void agregaSobreResenasAnterioresAunqueHotelNoTuvieraResumen() {
        ResenaHotelFirebase.Resumen resumen = ResenaHotelFirebase.resumir(Collections.singletonList(resena("antigua", 7)), resena("nueva", 10));
        assertEquals(2, resumen.cantidad);
        assertEquals(8.5d, resumen.promedio, 0);
        assertEquals(0d, ResenaHotelFirebase.resumir(Collections.emptyList(), null).promedio, 0);
    }

    @Test public void rechazaReintentoConPuntuacionOCriterioDiferente() {
        Review previa = resena("b1", 9);
        assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.exigirMismoPedido(previa, 8, previa.getComentario()));
        assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.exigirMismoPedido(previa, 9, "Otro comentario"));
        assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.resumir(Collections.singletonList(previa), resena("b1", 7)));
    }

    @Test public void rechazaMezclarHotelesEnUnResumen() {
        Review otra = new Review("b2", "hotel-2", "Otro cliente", 8, "Comentario", LocalDate.now());
        assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.resumir(Collections.singletonList(resena("b1", 9)), otra));
    }

    @Test public void fotoInvalidaNoSeInterpretaComoArchivoLocal() {
        Map<String, Object> datos = datos();
        datos.put("autorFotoUrl", "file:///private/picture.jpg");
        assertNull(ResenaHotelFirebase.desde("b1", "hotel-1", datos).getAutorFotoUrl());
        datos.put("autorFotoUrl", "https://example.test/avatar.jpg");
        assertEquals("https://example.test/avatar.jpg", ResenaHotelFirebase.desde("b1", "hotel-1", datos).getAutorFotoUrl());
    }

    @Test public void revisionAusenteValeCeroYNoAceptaFraccionesONegativos() {
        Map<String, Object> hotel = new HashMap<>();
        assertEquals(0, ResenaHotelFirebase.revision(hotel));
        hotel.put("resenasRevision", 3L);
        assertEquals(3, ResenaHotelFirebase.revision(hotel));
        for (Object valor : new Object[]{-1L, 1.5d, "1", Double.NaN, Long.MAX_VALUE}) {
            hotel.put("resenasRevision", valor);
            assertThrows(IllegalArgumentException.class, () -> ResenaHotelFirebase.revision(hotel));
        }
    }

    private static Map<String, Object> datos() {
        return ResenaHotelFirebase.datos(resena("b1", 9), "cliente-1");
    }
    private static Review resena(String id, float rating) {
        return new Review(id, "hotel-1", "Cliente Prueba", rating, "Una buena estadía", LocalDate.of(2026, 11, 15));
    }
    private static Booking reserva(BookingStatus estado) {
        return new Booking("b1", "RES-b1", "hotel-1", "room-1", "cliente-1",
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 3), 1, 100, estado);
    }
}
