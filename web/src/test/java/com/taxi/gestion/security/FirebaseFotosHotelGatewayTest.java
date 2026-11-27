package com.taxi.gestion.security;

import com.taxi.gestion.exception.AccesoNoAutorizadoException;
import com.taxi.gestion.exception.ConflictoEstadoException;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class FirebaseFotosHotelGatewayTest {
    private Map<String, Object> perfil() { return new HashMap<>(Map.of("rol", "ADMIN_HOTEL", "activo", true, "hotelId", "hotel-1")); }
    private Map<String, Object> hotel() { return new HashMap<>(Map.of("administradorId", "admin-1")); }

    @Test void exigeAdministradorActivoYAsignacionEnAmbosDocumentos() {
        assertDoesNotThrow(() -> FirebaseFotosHotelGateway.comprobarAsignacion("admin-1", "hotel-1", perfil(), hotel()));
        for (Map<String, Object> perfil : List.of(Map.<String, Object>of("rol", "CLIENTE", "activo", true, "hotelId", "hotel-1"),
                Map.<String, Object>of("rol", "SUPERADMIN", "activo", true, "hotelId", "hotel-1"),
                Map.<String, Object>of("rol", "ADMIN_HOTEL", "activo", false, "hotelId", "hotel-1"),
                Map.<String, Object>of("rol", "ADMIN_HOTEL", "activo", true, "hotelId", "otro"))) {
            assertThrows(AccesoNoAutorizadoException.class,
                    () -> FirebaseFotosHotelGateway.comprobarAsignacion("admin-1", "hotel-1", perfil, hotel()));
        }
        assertThrows(AccesoNoAutorizadoException.class, () -> FirebaseFotosHotelGateway.comprobarAsignacion(
                "admin-1", "hotel-1", perfil(), Map.of("administradorId", "otro")));
        assertThrows(AccesoNoAutorizadoException.class, () -> FirebaseFotosHotelGateway.comprobarAsignacion(
                "admin-1", "hotel-1", perfil(), null));
    }
    @Test void conservaUrlsPreviasValidasPeroNoAceptaEsquemasOListasForjadas() {
        assertEquals(List.of("https://example.test/foto.jpg"), FirebaseFotosHotelGateway.fotos(
                Map.of("fotos", List.of("https://example.test/foto.jpg"))));
        assertTrue(FirebaseFotosHotelGateway.fotos(Map.of()).isEmpty());
        assertThrows(ConflictoEstadoException.class, () -> FirebaseFotosHotelGateway.fotos(Map.of("fotos", "no-lista")));
        assertThrows(ConflictoEstadoException.class, () -> FirebaseFotosHotelGateway.fotos(Map.of("fotos", List.of("file:///privado"))));
        assertThrows(ConflictoEstadoException.class, () -> FirebaseFotosHotelGateway.fotos(Map.of("fotos", List.of("https://u:p@example.test/foto"))));
    }
}
