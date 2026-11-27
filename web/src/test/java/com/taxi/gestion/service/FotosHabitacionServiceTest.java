package com.taxi.gestion.service;

import com.taxi.gestion.dto.response.FotoHabitacionResponse;
import com.taxi.gestion.exception.*;
import com.taxi.gestion.storage.ProveedorFotoHotel;
import com.taxi.gestion.storage.ValidadorImagen;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class FotosHabitacionServiceTest {
    private static final String ID = "123e4567-e89b-12d3-a456-426614174000";
    private final FirmaFotoHotel firma = new FirmaFotoHotel("clave-sintetica-solo-prueba-habitaciones");
    private final FirebaseFake firebase = new FirebaseFake();
    private final CloudinaryFake cloudinary = new CloudinaryFake();
    private final FotosHabitacionService servicio = new FotosHabitacionService(firebase, cloudinary, firma, new ValidadorImagen());

    @Test void confirmaLaHabitacionYUnReintentoNoDuplicaFotos() throws Exception {
        var archivo = png(1);
        var creada = subir(archivo);
        assertEquals("hotel-1", creada.hotelId()); assertEquals("room-1", creada.habitacionId());
        assertEquals(ID, creada.solicitudId()); assertEquals(List.of(creada.url()), creada.fotos());
        assertEquals(creada, subir(archivo));
        assertEquals(1, cloudinary.llamadas); assertEquals(1, firebase.confirmaciones);
        assertTrue(firma.valida(firebase.operaciones.values().iterator().next()));
    }
    @Test void admiteCuatroPeroRechazaLaQuintaAntesDeSubir() throws Exception {
        for (int i = 0; i < 4; i++) servicio.subir("admin", "hotel-1", "room-1", UUID.randomUUID().toString(), png(i));
        assertEquals(4, firebase.fotos.size());
        assertThrows(ConflictoEstadoException.class, () -> subir(png(9)));
        assertEquals(4, cloudinary.llamadas); assertEquals(4, firebase.operaciones.size());
    }
    @Test void rechazoPorAsignacionONoExistirLaHabitacionNoTocaCloudinary() throws Exception {
        firebase.denegado = true;
        assertThrows(AccesoNoAutorizadoException.class, () -> subir(png(1)));
        firebase.denegado = false; firebase.noExiste = true;
        assertThrows(ConflictoEstadoException.class, () -> subir(png(1)));
        assertEquals(0, cloudinary.llamadas); assertTrue(firebase.operaciones.isEmpty());
    }
    @Test void solicitudConDistintaImagenEsConflicto() throws Exception {
        subir(png(1));
        assertThrows(ConflictoEstadoException.class, () -> subir(png(2)));
        assertEquals(1, cloudinary.llamadas);
    }
    @Test void laFirmaImpideCambiarHabitacionYUrlAunqueLasReglasSeanAmplias() throws Exception {
        subir(png(1));
        var op = firebase.operaciones.values().iterator().next();
        var original = new HashMap<>(op);
        op.put("habitacionId", "room-otro");
        assertFalse(firma.valida(op));
        assertThrows(ConflictoEstadoException.class, () -> subir(png(1)));
        op.clear(); op.putAll(original); op.remove("habitacionId");
        assertFalse(firma.valida(op));
        op.clear(); op.putAll(original); op.put("url", "https://example.test/forjada.jpg");
        assertThrows(ConflictoEstadoException.class, () -> subir(png(1)));
        assertEquals(1, cloudinary.llamadas);
    }
    @Test void elMismoUuidEnOtraHabitacionTieneSuPropiaOperacionYRecurso() throws Exception {
        String primera = subir(png(1)).url();
        String otra = servicio.subir("admin", "hotel-1", "room-2", ID, png(1)).url();
        assertNotEquals(primera, otra); assertEquals(2, firebase.operaciones.size()); assertEquals(2, cloudinary.activos.size());
    }
    @Test void noAsociaFotoSiCambioLaAsignacionAlFinalYReutilizaElRecursoAlReintentar() throws Exception {
        firebase.denegarAlConfirmar = true;
        assertThrows(AccesoNoAutorizadoException.class, () -> subir(png(1)));
        assertTrue(firebase.fotos.isEmpty()); assertEquals(1, cloudinary.activos.size());
        firebase.denegarAlConfirmar = false; subir(png(1));
        assertEquals(1, cloudinary.activos.size()); assertEquals(1, firebase.fotos.size());
    }
    @Test void resultadoPerdidoDeCloudinaryReutilizaElRecursoDeterminista() throws Exception {
        cloudinary.fallar = true;
        assertThrows(FotoHotelNoDisponibleException.class, () -> subir(png(1)));
        assertTrue(firebase.fotos.isEmpty());
        cloudinary.fallar = false; subir(png(1));
        assertEquals(1, cloudinary.activos.size()); assertEquals(1, firebase.fotos.size());
    }
    @Test void unReintentoNoRestauraUnaFotoRetirada() throws Exception {
        subir(png(1)); firebase.fotos.clear();
        assertThrows(ConflictoEstadoException.class, () -> subir(png(1)));
        assertTrue(firebase.fotos.isEmpty()); assertEquals(1, cloudinary.llamadas);
    }
    @Test void limiteQueSeAlcanzaDuranteLaSubidaNoAgregaUnaQuintaFoto() throws Exception {
        firebase.llenarAlConfirmar = true;
        assertThrows(ConflictoEstadoException.class, () -> subir(png(1)));
        assertEquals(4, firebase.fotos.size()); assertEquals(0, firebase.confirmaciones);
        assertFalse(Boolean.TRUE.equals(firebase.operaciones.values().iterator().next().get("completa")));
    }
    @Test void rechazaArchivoFalsoGrandeEIdentificadoresNoValidos() {
        for (byte[] bytes : new byte[][]{new byte[0], "falso".getBytes(), new byte[5 * 1024 * 1024 + 1]})
            assertThrows(ReglaNegocioException.class, () -> subir(new MockMultipartFile("archivo", bytes)));
        assertThrows(ReglaNegocioException.class, () -> servicio.subir("admin", "hotel-1", "../room", ID, png(1)));
        assertThrows(ReglaNegocioException.class, () -> servicio.subir("admin", "hotel-1", "room-1", "mal-uuid", png(1)));
        assertEquals(0, cloudinary.llamadas);
    }
    private FotoHabitacionResponse subir(MockMultipartFile archivo) { return servicio.subir("admin", "hotel-1", "room-1", ID, archivo); }
    private static MockMultipartFile png(int color) throws Exception {
        var imagen = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB); imagen.setRGB(0, 0, color);
        var bytes = new ByteArrayOutputStream(); ImageIO.write(imagen, "png", bytes);
        return new MockMultipartFile("archivo", "foto.png", "image/png", bytes.toByteArray());
    }
    private final class FirebaseFake implements FotosHabitacionGateway {
        final Map<String, Map<String, Object>> operaciones = new HashMap<>();
        final List<String> fotos = new ArrayList<>();
        boolean denegado, noExiste, denegarAlConfirmar, llenarAlConfirmar; int confirmaciones;
        public List<String> verificarHabitacion(String uid, String hotelId, String habitacionId) {
            if (denegado) throw new AccesoNoAutorizadoException("Asignacion ajena");
            if (noExiste) throw new ConflictoEstadoException("Guarda la habitacion");
            return new ArrayList<>(fotos);
        }
        public Map<String, Object> buscarOperacionHabitacion(String id) { return operaciones.get(id); }
        public Map<String, Object> reservarOperacionHabitacion(String id, Map<String, Object> datos) {
            return operaciones.computeIfAbsent(id, ignorado -> new HashMap<>(datos));
        }
        public FotoHabitacionResponse confirmarHabitacion(String id, Map<String, Object> datos, String url) {
            if (denegarAlConfirmar) throw new AccesoNoAutorizadoException("Asignacion cambiada");
            if (!firma.valida(datos)) throw new AssertionError("Operacion no firmada");
            if (llenarAlConfirmar) for (int i = 0; i < 4; i++) fotos.add("https://example.test/" + i + ".jpg");
            if (!fotos.contains(url)) { if (fotos.size() >= 4) throw FotosHabitacionService.maximo(); fotos.add(url); }
            operaciones.put(id, new HashMap<>(datos)); confirmaciones++;
            return new FotoHabitacionResponse((String) datos.get("hotelId"), (String) datos.get("habitacionId"),
                    (String) datos.get("solicitudId"), url, fotos);
        }
    }
    private static final class CloudinaryFake implements ProveedorFotoHotel {
        final Set<String> activos = new HashSet<>(); int llamadas; boolean fallar;
        public String publicId(String destino, String solicitud, String sha) { return "demo/hoteles/" + destino + "/" + solicitud + "-" + sha; }
        public String guardar(byte[] bytes, String id) {
            llamadas++; activos.add(id);
            if (fallar) throw new FotoHotelNoDisponibleException();
            return "https://res.cloudinary.com/demo/image/upload/v1/" + id + ".png";
        }
    }
}
