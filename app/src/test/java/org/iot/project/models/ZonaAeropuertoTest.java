package org.iot.project.models;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ZonaAeropuertoTest {

    private static Hotel hotel(String ciudad, String distrito) {
        return new Hotel("H1", "Hotel", distrito, ciudad);
    }

    @Test
    public void proponeElAeropuertoDeLaCiudadDelHotel() {
        assertEquals("Aeropuerto Internacional Jorge Chávez",
                ZonaAeropuerto.paraHotel(hotel("Lima", "Miraflores")));
        assertEquals("Aeropuerto Internacional Alejandro Velasco Astete",
                ZonaAeropuerto.paraHotel(hotel("Cusco", "San Blas")));
        assertEquals("Aeropuerto Internacional Alfredo Rodríguez Ballón",
                ZonaAeropuerto.paraHotel(hotel("Arequipa", "Cercado")));
    }

    @Test
    public void unaCiudadSinCatalogoNoHeredaElAeropuertoDeOtraZona() {
        String destino = ZonaAeropuerto.paraHotel(hotel("Ciudad Nueva", "Centro"));
        assertTrue(destino.contains("Ciudad Nueva"));
    }

    @Test
    public void laZonaEsLaCiudadDelHotel() {
        assertEquals("Cusco", ZonaAeropuerto.zona(hotel("Cusco", "San Blas")));
    }
}
