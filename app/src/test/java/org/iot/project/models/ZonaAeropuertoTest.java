package org.iot.project.models;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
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
    public void limaMetropolitanaYCallaoCompartenElNuevoTerminalJorgeChavez() {
        for (String ciudad : new String[]{"Lima", "  LIMA   METROPOLITANA  ", "Callao, Perú",
                "Provincia Constitucional del Callao", "Provincia de Lima"}) {
            String destino = ZonaAeropuerto.paraHotel(hotel(ciudad, "Centro"));
            assertEquals("Aeropuerto Internacional Jorge Chávez", destino);
            ZonaAeropuerto.Coordenadas punto = ZonaAeropuerto.coordenadas(destino);
            assertNotNull(punto);
            assertEquals(-12.029796, punto.latitud, 0d);
            assertEquals(-77.116329, punto.longitud, 0d);
        }
        assertEquals("Aeropuerto Internacional Jorge Chávez",
                ZonaAeropuerto.paraHotel(hotel("", "Callao")));
        assertNotNull(ZonaAeropuerto.coordenadas(" AEROPUERTO  JORGE CHAVEZ "));
    }

    @Test
    public void reconoceLocalidadesMetropolitanasSinConfundirDistritosHomonimos() {
        for (String localidad : new String[]{"Miraflores", "Breña", "San Martín de Porres",
                "Ventanilla", "Mi Perú", "La Punta, Callao, Perú"}) {
            assertEquals("Aeropuerto Internacional Jorge Chávez",
                    ZonaAeropuerto.paraHotel(hotel(localidad, "")));
        }
        Hotel mirafloresArequipa = hotel("Miraflores", "");
        mirafloresArequipa.setUbicacion(-16.39, -71.52);
        assertNull(ZonaAeropuerto.coordenadas(ZonaAeropuerto.paraHotel(mirafloresArequipa)));
        assertEquals("Aeropuerto Internacional Alfredo Rodríguez Ballón",
                ZonaAeropuerto.paraHotel(hotel("Arequipa", "Miraflores")));
    }

    @Test
    public void cadaCiudadDelCatalogoProponeUnPuntoEnPeru() {
        for (String ciudad : new String[]{"Cusco", "Cuzco", "Arequipa", "Trujillo", "Chiclayo",
                "Piura", "Iquitos", "Juliaca", "Puno", "Tacna", "Huaraz", "Tarapoto",
                "Pucallpa", "Puerto Maldonado"}) {
            String nombre = ZonaAeropuerto.paraHotel(hotel(ciudad, "Centro"));
            ZonaAeropuerto.Coordenadas punto = ZonaAeropuerto.coordenadas(nombre);
            assertNotNull(ciudad, punto);
            assertTrue(ciudad, punto.latitud < 0 && punto.latitud > -19);
            assertTrue(ciudad, punto.longitud < -68 && punto.longitud > -82);
        }
    }

    @Test
    public void unaCiudadSinCatalogoNoHeredaElAeropuertoDeOtraZona() {
        String destino = ZonaAeropuerto.paraHotel(hotel("Ciudad Nueva", "Centro"));
        assertTrue(destino.contains("Ciudad Nueva"));
        assertNull(ZonaAeropuerto.coordenadas(destino));
        assertNull(ZonaAeropuerto.coordenadas("Aeropuerto Internacional Jorge Chávez - otro acceso"));
        assertNull(ZonaAeropuerto.coordenadas(ZonaAeropuerto.paraHotel(null)));
    }

    @Test
    public void laZonaEsLaCiudadDelHotel() {
        assertEquals("Cusco", ZonaAeropuerto.zona(hotel("Cusco", "San Blas")));
    }
}
