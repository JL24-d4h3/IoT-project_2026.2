package org.iot.project.data.firebase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.iot.project.models.Booking;
import org.iot.project.models.BookingStatus;
import org.iot.project.models.Hotel;
import org.iot.project.models.TaxiService;
import org.iot.project.models.ZonaAeropuerto;
import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;

public class TaxiDestinoTest {
    private final LocalDate fecha = LocalDate.now().plusDays(2);
    private final Hotel hotel = new Hotel("h1", "Hotel", "La Punta", "Callao");
    private final Booking reserva = new Booking("r1", "RES-1", "h1", "hab1", "c1",
            fecha.minusDays(1), fecha, 1, 150, BookingStatus.CONFIRMADA);

    private TaxiService borrador(String destino) {
        return new TaxiService("r1", "", "r1", "c1").withRuta("Hotel", destino)
                .withProgramacion(fecha, LocalTime.NOON, false);
    }

    private Map<String, Object> documento(TaxiService borrador) {
        hotel.setUbicacion(-12.07, -77.16);
        hotel.setMontoMinimoTaxi(0d);
        TaxiService pedido = TaxiFirebase.pedido(borrador, "c1");
        TaxiService servicio = TaxiFirebase.nuevo(pedido, reserva, hotel, "c1");
        return TaxiFirebase.documento(servicio, hotel.getId());
    }

    @Test public void conservaAmbosExtremosDelViajeDeCallaoAlJorgeChavez() {
        Map<String, Object> datos = documento(borrador(ZonaAeropuerto.paraHotel(hotel)));
        assertEquals("Aeropuerto Internacional Jorge Chávez", datos.get("destino"));
        assertEquals(-12.029796, datos.get("latDestino"));
        assertEquals(-77.116329, datos.get("lngDestino"));
        TaxiService leido = TaxiFirebase.desde("r1", datos);
        assertEquals(-12.07, leido.getLatRecojo(), 0d);
        assertEquals(-77.16, leido.getLngRecojo(), 0d);
        assertEquals(-12.029796, leido.getLatDestino(), 0d);
        assertEquals(-77.116329, leido.getLngDestino(), 0d);
    }

    @Test public void respetaLasCoordenadasGuardadasAunqueDifieranDelCatalogo() {
        Map<String, Object> datos = documento(borrador(ZonaAeropuerto.paraHotel(hotel))
                .withDestino(-12.03, -77.115));
        TaxiService leido = TaxiFirebase.desde("r1", datos);
        assertEquals(-12.03, leido.getLatDestino(), 0d);
        assertEquals(-77.115, leido.getLngDestino(), 0d);
    }

    @Test public void admiteTrasladosAnterioresSinCoordenadasDeDestino() {
        Map<String, Object> datos = documento(borrador("Aeropuerto"));
        assertFalse(datos.containsKey("latDestino"));
        assertFalse(datos.containsKey("lngDestino"));
        assertFalse(TaxiFirebase.desde("r1", datos).hasDestino());
        datos.put("destino", "Aeropuerto Jorge Chávez");
        assertEquals(-77.116329, TaxiFirebase.desde("r1", datos).getLngDestino(), 0d);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rechazaUnPuntoParcial() {
        Map<String, Object> datos = documento(borrador("Aeropuerto"));
        datos.put("latDestino", -12.03);
        TaxiFirebase.desde("r1", datos);
    }
}
