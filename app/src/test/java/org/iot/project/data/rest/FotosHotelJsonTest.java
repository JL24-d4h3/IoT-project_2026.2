package org.iot.project.data.rest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class FotosHotelJsonTest {
    private static final String ID = "12345678-1234-1234-1234-123456789012";
    private static final String FOTO = "https://res.cloudinary.com/demo/image/upload/hotel-demo.jpg";
    private JsonObject respuesta() {
        JsonObject respuesta = new JsonObject();
        respuesta.addProperty("hotelId", "hotel-demo"); respuesta.addProperty("solicitudId", ID);
        respuesta.addProperty("url", FOTO);
        JsonArray fotos = new JsonArray(); fotos.add("https://example.com/foto-anterior.jpg"); fotos.add(FOTO);
        respuesta.add("fotos", fotos); return respuesta;
    }
    @Test public void confirmaSoloLaFotoAsociadaAlHotelYALaSolicitud() {
        assertEquals(FOTO, FotosHotelJson.confirmar(respuesta(), "hotel-demo", ID));
        assertThrows(IllegalArgumentException.class, () -> FotosHotelJson.confirmar(respuesta(), "otro-hotel", ID));
        assertThrows(IllegalArgumentException.class, () -> FotosHotelJson.confirmar(respuesta(), "hotel-demo", "otro-envio"));
    }
    @Test public void unaUrlSinAsociacionConfirmadaNoEsExito() {
        JsonObject respuesta = respuesta(); respuesta.getAsJsonArray("fotos").remove(1);
        assertThrows(IllegalArgumentException.class, () -> FotosHotelJson.confirmar(respuesta, "hotel-demo", ID));
    }
    @Test public void rechazaUrlsAjenasYLimiteDeFotosExcedido() {
        JsonObject ajena = respuesta(); ajena.addProperty("url", "https://example.com/foto.jpg");
        assertThrows(IllegalArgumentException.class, () -> FotosHotelJson.confirmar(ajena, "hotel-demo", ID));
        JsonObject demasiadas = respuesta();
        for (int indice = 0; indice < 12; indice++) demasiadas.getAsJsonArray("fotos").add("https://example.com/" + indice + ".jpg");
        assertThrows(IllegalArgumentException.class, () -> FotosHotelJson.confirmar(demasiadas, "hotel-demo", ID));
    }
}
