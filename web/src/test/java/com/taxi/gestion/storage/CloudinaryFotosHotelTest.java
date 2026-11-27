package com.taxi.gestion.storage;

import com.taxi.gestion.exception.FotoHotelNoDisponibleException;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class CloudinaryFotosHotelTest {
    @Test void fotosDeClientesUsanCarpetaIndependienteSinDatosPersonalesEnElNombre() {
        var proveedor = new CloudinaryFotosHotel("demo", "clave-prueba", "secreto-prueba", "iot");
        assertEquals("iot/clientes/hash-publico/uuid-sha", proveedor.publicIdCliente("hash-publico", "uuid", "sha"));
        assertEquals("iot/hoteles/hash-publico/uuid-sha", proveedor.publicId("hash-publico", "uuid", "sha"));
    }
    private Map<String, Object> respuesta() {
        return new HashMap<>(Map.of("public_id", "demo/hoteles/id", "resource_type", "image", "type", "upload",
                "width", 2, "height", 2, "format", "png", "secure_url", "https://res.cloudinary.com/demo/image/upload/v1/demo/hoteles/id.png"));
    }
    @Test void aceptaConfirmacionNuevaYExistenteSoloDelMismoRecurso() {
        var resultado = respuesta();
        assertEquals(resultado.get("secure_url"), CloudinaryFotosHotel.confirmar(resultado, "demo/hoteles/id", "demo"));
        resultado.put("existing", true);
        assertEquals(resultado.get("secure_url"), CloudinaryFotosHotel.confirmar(resultado, "demo/hoteles/id", "demo"));
    }
    @Test void rechazaUrlOIdentidadTipoODimensionesAjenas() {
        for (Map.Entry<String, Object> cambio : Map.<String, Object>of("public_id", "ajeno", "resource_type", "raw", "type", "private",
                "width", 0, "format", "svg", "secure_url", "https://example.test/foto.png").entrySet()) {
            var resultado = respuesta(); resultado.put(cambio.getKey(), cambio.getValue());
            assertThrows(FotoHotelNoDisponibleException.class, () -> CloudinaryFotosHotel.confirmar(resultado, "demo/hoteles/id", "demo"));
        }
        var ajena = respuesta(); ajena.put("secure_url", "https://res.cloudinary.com/demo/image/upload/v1/otro.png");
        assertThrows(FotoHotelNoDisponibleException.class, () -> CloudinaryFotosHotel.confirmar(ajena, "demo/hoteles/id", "demo"));
    }
}
