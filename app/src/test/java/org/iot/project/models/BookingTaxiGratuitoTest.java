package org.iot.project.models;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class BookingTaxiGratuitoTest {

    private static Booking reserva() {
        return new Booking("b1", "", "h1", "r1", "c1",
                LocalDate.now().plusDays(1), LocalDate.now().plusDays(2), 2, 100d,
                BookingStatus.CONFIRMADA);
    }

    @Test
    public void unMinimoNoConfiguradoNoRegalaElTraslado() {
        assertFalse(reserva().calificaParaTaxiGratuito(-1d));
    }

    @Test
    public void unMinimoCeroExplicitoSiIncluyeElTraslado() {
        assertTrue(reserva().calificaParaTaxiGratuito(0d));
    }

    @Test
    public void elTotalDebeAlcanzarElMinimoConfigurado() {
        assertTrue(reserva().calificaParaTaxiGratuito(100d));
        assertFalse(reserva().calificaParaTaxiGratuito(100.01d));
    }
}
