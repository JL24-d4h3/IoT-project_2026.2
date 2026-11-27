package org.iot.project.ui.superadmin.hoteles;

import org.iot.project.models.Hotel;
import org.iot.project.models.Role;
import org.iot.project.models.User;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class SuperadminHotelesBusquedaTest {
    @Test public void combinaBusquedaConFiltroDePublicacion() {
        Hotel publicado = hotel("1", "Hotel Paraíso", true);
        Hotel pendiente = hotel("2", "Paraíso Jardín", false);
        List<SuperadminHotelesViewModel.FilaHotel> filas = SuperadminHotelesViewModel.seleccionar(
                Arrays.asList(publicado, pendiente), Collections.emptyList(), true, " PARAISO ");
        assertEquals(1, filas.size());
        assertSame(pendiente, filas.get(0).hotel);
    }

    @Test public void buscaUbicacionDireccionIdYAdministradorEntreCampos() {
        Hotel hotel = hotel("hotel-bosque", "Paraíso", false);
        hotel.setAdministradorId("admin-1");
        User administrador = new User("admin-1", "María", "Ríos", Role.ADMIN_HOTEL);
        for (String consulta : Arrays.asList("CUSCO", "san blas", "AVENIDA", "hotel-bosque", "maria rios", "maria cusco")) {
            List<SuperadminHotelesViewModel.FilaHotel> filas = SuperadminHotelesViewModel.seleccionar(
                    Collections.singletonList(hotel), Collections.singletonList(administrador), false, consulta);
            assertEquals(consulta, 1, filas.size());
            assertEquals("María Ríos", filas.get(0).administrador);
        }
    }

    @Test public void consultaVaciaConservaOrdenYSinAdminNoFalla() {
        Hotel primero = hotel("1", "Primero", false);
        Hotel segundo = hotel("2", "Segundo", true);
        List<SuperadminHotelesViewModel.FilaHotel> filas = SuperadminHotelesViewModel.seleccionar(
                Arrays.asList(primero, segundo), Collections.emptyList(), false, " \t ");
        assertEquals(2, filas.size());
        assertSame(primero, filas.get(0).hotel);
        assertSame(segundo, filas.get(1).hotel);
        assertTrue(filas.get(0).sinAsignar);
    }

    @Test public void busquedaSinCoincidenciasNoModificaLaFuenteNiLaAsignacion() {
        Hotel hotel = hotel("1", "Paraíso", false);
        hotel.setAdministradorId("admin-inactivo");
        List<Hotel> hoteles = Collections.singletonList(hotel);
        assertTrue(SuperadminHotelesViewModel.seleccionar(hoteles, Collections.emptyList(), false,
                "inexistente").isEmpty());
        List<SuperadminHotelesViewModel.FilaHotel> filas = SuperadminHotelesViewModel.seleccionar(
                hoteles, Collections.emptyList(), false, "admin-inactivo");
        assertEquals(1, filas.size());
        assertEquals("admin-inactivo", filas.get(0).hotel.getAdministradorId());
        assertTrue(!filas.get(0).sinAsignar);
    }

    private static Hotel hotel(String id, String nombre, boolean publicado) {
        Hotel hotel = new Hotel(id, nombre, "San Blas", "Cusco");
        hotel.setDireccion("Avenida Central 10");
        hotel.setPublicado(publicado);
        return hotel;
    }
}
