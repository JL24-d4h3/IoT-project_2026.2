package com.taxi.gestion.security;

import com.taxi.gestion.exception.ConflictoEstadoException;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;

class FirebaseFotosHabitacionGatewayTest {
    private Map<String, Object> room(String id) {
        return Map.of("id", id, "hotelId", "hotel-1", "tipo", "Doble", "numero", "201", "precioNoche", 150.0);
    }
    @Test void soloCambiaFotosDeLaHabitacionSeleccionadaYConservaLosDemasCampos() {
        var primera = room("room-1"); var otra = room("room-2");
        var copia = FirebaseFotosHotelGateway.habitaciones(Map.of("habitaciones", List.of(primera, otra)), "hotel-1");
        FirebaseFotosHotelGateway.asociarFotoHabitacion(copia, "room-1", "https://example.test/foto.jpg");
        assertEquals(List.of("https://example.test/foto.jpg"), FirebaseFotosHotelGateway.fotosHabitacion(copia, "room-1"));
        assertTrue(FirebaseFotosHotelGateway.fotosHabitacion(copia, "room-2").isEmpty());
        assertEquals(150.0, copia.get(0).get("precioNoche")); assertEquals("201", copia.get(0).get("numero"));
        assertEquals(otra, copia.get(1)); assertFalse(primera.containsKey("fotos"));
    }
    @Test void noCreaUnaHabitacionAusenteNiTomaUnaDeOtroHotelODuplicada() {
        assertThrows(ConflictoEstadoException.class, () -> FirebaseFotosHotelGateway.fotosHabitacion(List.of(), "room-1"));
        assertThrows(ConflictoEstadoException.class, () -> FirebaseFotosHotelGateway.habitaciones(
                Map.of("habitaciones", List.of(Map.of("id", "room-1", "hotelId", "ajeno"))), "hotel-1"));
        assertThrows(ConflictoEstadoException.class, () -> FirebaseFotosHotelGateway.habitaciones(
                Map.of("habitaciones", List.of(room("room-1"), room("room-1"))), "hotel-1"));
        assertThrows(ConflictoEstadoException.class, () -> FirebaseFotosHotelGateway.habitaciones(
                Map.of("habitaciones", "no-lista"), "hotel-1"));
    }
    @Test void maximoCuatroYAsociacionIdempotenteSeCompruebanSobreElEstadoActual() {
        var habitaciones = FirebaseFotosHotelGateway.habitaciones(Map.of("habitaciones", List.of(room("room-1"))), "hotel-1");
        var fotos = IntStream.range(0, 4).mapToObj(i -> "https://example.test/" + i + ".jpg").toList();
        fotos.forEach(url -> FirebaseFotosHotelGateway.asociarFotoHabitacion(habitaciones, "room-1", url));
        assertDoesNotThrow(() -> FirebaseFotosHotelGateway.asociarFotoHabitacion(habitaciones, "room-1", fotos.get(0)));
        assertThrows(ConflictoEstadoException.class, () -> FirebaseFotosHotelGateway.asociarFotoHabitacion(habitaciones,
                "room-1", "https://example.test/quinta.jpg"));
        assertEquals(fotos, FirebaseFotosHotelGateway.fotosHabitacion(habitaciones, "room-1"));
    }
    @Test void rechazaListaCorruptaYCincoFotosPrevias() {
        for (Object valor : List.of("no-lista", List.of("file:///privado"), IntStream.range(0, 5).mapToObj(i -> "https://example.test/" + i).toList())) {
            var habitacion = new java.util.HashMap<>(room("room-1")); habitacion.put("fotos", valor);
            assertThrows(ConflictoEstadoException.class, () -> FirebaseFotosHotelGateway.fotosHabitacion(List.of(habitacion), "room-1"));
        }
    }
}
