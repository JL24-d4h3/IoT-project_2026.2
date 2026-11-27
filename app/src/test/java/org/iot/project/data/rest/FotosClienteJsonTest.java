package org.iot.project.data.rest;

import com.google.gson.JsonObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class FotosClienteJsonTest {
    private JsonObject respuesta() {
        JsonObject json = new JsonObject();
        json.addProperty("usuarioId", "cliente-1"); json.addProperty("solicitudId", "operacion-1");
        json.addProperty("url", "https://res.cloudinary.com/demo/image/upload/v1/usuarios/perfil.jpg");
        return json;
    }
    @Test public void confirmaFotoLigadaAUsuarioYOperacion() {
        assertEquals(respuesta().get("url").getAsString(), FotosClienteJson.confirmar(respuesta(), "cliente-1", "operacion-1"));
    }
    @Test public void noAceptaRespuestaDeOtroUsuarioNiOtraSolicitud() {
        assertThrows(IllegalArgumentException.class, () -> FotosClienteJson.confirmar(respuesta(), "cliente-2", "operacion-1"));
        assertThrows(IllegalArgumentException.class, () -> FotosClienteJson.confirmar(respuesta(), "cliente-1", "operacion-2"));
        assertThrows(IllegalArgumentException.class, () -> FotosClienteJson.confirmar(null, "cliente-1", "operacion-1"));
    }
    @Test public void fotoSoloAceptaCloudinaryHttpsSinCredencialesORedireccion() {
        for (String url : new String[]{"http://res.cloudinary.com/demo/image/upload/a.jpg", "https://example.test/image/upload/a.jpg",
                "https://res.cloudinary.com@evil.test/demo/image/upload/a.jpg", "https://u@res.cloudinary.com/demo/image/upload/a.jpg",
                "https://res.cloudinary.com/demo/image/upload/a.jpg?x=1", "https://res.cloudinary.com/demo/image/upload/a.jpg#x",
                "file:///privado.jpg", "https://res.cloudinary.com/", "https://res.cloudinary.com:444/demo/image/upload/a.jpg"}) {
            JsonObject json = respuesta(); json.addProperty("url", url);
            assertThrows(url, IllegalArgumentException.class, () -> FotosClienteJson.confirmar(json, "cliente-1", "operacion-1"));
        }
    }
    @Test public void noConvierteTiposInesperadosEnIdentidades() {
        JsonObject json = respuesta(); json.addProperty("usuarioId", 1);
        assertThrows(IllegalArgumentException.class, () -> FotosClienteJson.confirmar(json, "1", "operacion-1"));
        JsonObject urlInvalida = respuesta(); urlInvalida.add("url", new com.google.gson.JsonArray());
        assertThrows(IllegalArgumentException.class, () -> FotosClienteJson.confirmar(urlInvalida, "cliente-1", "operacion-1"));
    }
}
