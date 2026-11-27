package org.iot.project.data.rest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class FotosHabitacionJsonTest {
    private static final String FOTO = "https://res.cloudinary.com/demo/image/upload/cuarto.jpg";
    private JsonObject respuesta() {
        JsonObject datos = new JsonObject();
        datos.addProperty("hotelId", "hotel"); datos.addProperty("habitacionId", "cuarto");
        datos.addProperty("solicitudId", "solicitud"); datos.addProperty("url", FOTO);
        JsonArray fotos = new JsonArray(); fotos.add(FOTO); datos.add("fotos", fotos); return datos;
    }
    @Test public void compruebaHabitacionHotelYSolicitudAntesDeConfirmar() {
        assertEquals(FOTO, FotosHabitacionJson.confirmar(respuesta(), "hotel", "cuarto", "solicitud"));
        assertThrows(IllegalArgumentException.class, () -> FotosHabitacionJson.confirmar(respuesta(), "otro", "cuarto", "solicitud"));
        assertThrows(IllegalArgumentException.class, () -> FotosHabitacionJson.confirmar(respuesta(), "hotel", "otra", "solicitud"));
        assertThrows(IllegalArgumentException.class, () -> FotosHabitacionJson.confirmar(respuesta(), "hotel", "cuarto", "otra"));
    }
    @Test public void unaQuintaFotoSeRechazaAunqueElLimiteDelHotelSeaMayor() {
        JsonObject datos = respuesta();
        for (int i = 1; i <= 4; i++) datos.getAsJsonArray("fotos").add("https://example.com/" + i + ".jpg");
        assertThrows(IllegalArgumentException.class, () -> FotosHabitacionJson.confirmar(datos, "hotel", "cuarto", "solicitud"));
    }
    @Test public void unaUrlSinAsociacionOAjenaACloudinaryNoEsConfirmacion() {
        JsonObject datos = respuesta(); datos.add("fotos", new JsonArray());
        assertThrows(IllegalArgumentException.class, () -> FotosHabitacionJson.confirmar(datos, "hotel", "cuarto", "solicitud"));
        JsonObject ajena = respuesta(); ajena.addProperty("url", "https://example.com/ajena.jpg");
        assertThrows(IllegalArgumentException.class, () -> FotosHabitacionJson.confirmar(ajena, "hotel", "cuarto", "solicitud"));
    }
}
