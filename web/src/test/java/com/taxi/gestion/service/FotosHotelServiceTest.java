package com.taxi.gestion.service;

import com.taxi.gestion.dto.response.FotoHotelResponse;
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

class FotosHotelServiceTest {
    private static final String ID = "123e4567-e89b-12d3-a456-426614174000";
    private final FirmaFotoHotel firma = new FirmaFotoHotel("clave-sintetica-solo-prueba-2026-local");
    private final FirebaseFake firebase = new FirebaseFake();
    private final CloudinaryFake cloudinary = new CloudinaryFake();
    private final FotosHotelService servicio = new FotosHotelService(firebase, cloudinary, firma, new ValidadorImagen());

    @Test void guardaLaUrlConfirmadaYElReintentoNoVuelveASubirNiDuplicaLaGaleria() throws Exception {
        var foto = png(0xFF0000);
        FotoHotelResponse creada = servicio.subir("admin-1", "hotel-1", ID, foto);
        assertEquals("hotel-1", creada.hotelId()); assertEquals(ID, creada.solicitudId());
        assertEquals(List.of(creada.url()), creada.fotos());
        assertEquals(creada, servicio.subir("admin-1", "hotel-1", ID, foto));
        assertEquals(1, cloudinary.llamadas); assertEquals(1, cloudinary.activos.size());
        assertEquals(1, firebase.confirmaciones);
        var operacion = firebase.operaciones.values().iterator().next();
        assertTrue(firma.valida(operacion));
        assertFalse(operacion.containsKey("archivo")); assertFalse(operacion.containsKey("api_secret"));
    }

    @Test void mismaSolicitudConOtraImagenEsConflictoAntesDeSubir() throws Exception {
        servicio.subir("admin-1", "hotel-1", ID, png(0xFF0000));
        assertThrows(ConflictoEstadoException.class, () -> servicio.subir("admin-1", "hotel-1", ID, png(0x0000FF)));
        assertEquals(1, cloudinary.llamadas);
    }

    @Test void unClienteNoPuedeForjarLaUrlDeUnaOperacionGuardada() throws Exception {
        servicio.subir("admin-1", "hotel-1", ID, png(1));
        firebase.operaciones.values().iterator().next().put("url", "https://example.test/forjada.jpg");
        assertThrows(ConflictoEstadoException.class, () -> servicio.subir("admin-1", "hotel-1", ID, png(1)));
        assertEquals(1, cloudinary.llamadas);
    }

    @Test void asignacionAjenaSeRechazaAntesDeTocarCloudinary() throws Exception {
        firebase.denegado = true;
        assertThrows(AccesoNoAutorizadoException.class, () -> servicio.subir("admin-1", "hotel-1", ID, png(1)));
        assertEquals(0, cloudinary.llamadas); assertTrue(firebase.operaciones.isEmpty());
    }

    @Test void noSubeCuandoElHotelYaTieneDoceFotos() throws Exception {
        for (int i = 0; i < 12; i++) firebase.fotos.add("https://example.test/" + i + ".jpg");
        assertThrows(ConflictoEstadoException.class, () -> servicio.subir("admin-1", "hotel-1", ID, png(1)));
        assertTrue(firebase.operaciones.isEmpty()); assertEquals(0, cloudinary.llamadas);
    }

    @Test void cambioDeAsignacionDuranteLaSubidaNoAsociaFotoYSePuedeReanudar() throws Exception {
        firebase.denegarAlConfirmar = true;
        assertThrows(AccesoNoAutorizadoException.class, () -> servicio.subir("admin-1", "hotel-1", ID, png(1)));
        assertTrue(firebase.fotos.isEmpty()); assertEquals(1, cloudinary.activos.size());
        firebase.denegarAlConfirmar = false;
        servicio.subir("admin-1", "hotel-1", ID, png(1));
        assertEquals(1, cloudinary.activos.size()); assertEquals(1, firebase.fotos.size());
    }

    @Test void resultadoPerdidoDelProveedorReutilizaElMismoPublicId() throws Exception {
        cloudinary.fallarDespuesDeSubir = true;
        assertThrows(FotoHotelNoDisponibleException.class, () -> servicio.subir("admin-1", "hotel-1", ID, png(1)));
        assertEquals(1, cloudinary.activos.size()); assertTrue(firebase.fotos.isEmpty());
        cloudinary.fallarDespuesDeSubir = false;
        servicio.subir("admin-1", "hotel-1", ID, png(1));
        assertEquals(1, cloudinary.activos.size()); assertEquals(1, firebase.fotos.size());
    }

    @Test void reintentoNoResucitaLaFotoQueElUsuarioRetiroDespues() throws Exception {
        servicio.subir("admin-1", "hotel-1", ID, png(1)); firebase.fotos.clear();
        assertThrows(ConflictoEstadoException.class, () -> servicio.subir("admin-1", "hotel-1", ID, png(1)));
        assertTrue(firebase.fotos.isEmpty()); assertEquals(1, cloudinary.llamadas);
    }

    @Test void rechazaArchivosVaciosFalsosODeMasDeCincoMbSinSubir() {
        for (byte[] bytes : new byte[][]{new byte[0], "no es imagen".getBytes(), new byte[5 * 1024 * 1024 + 1]}) {
            assertThrows(ReglaNegocioException.class, () -> servicio.subir("admin-1", "hotel-1", ID,
                    new MockMultipartFile("archivo", "foto.jpg", "image/jpeg", bytes)));
        }
        assertEquals(0, cloudinary.llamadas);
    }

    @Test void detectaElContenidoEnVezDeConfiarEnElNombreOMime() throws Exception {
        var valido = png(1);
        var sinExtension = new MockMultipartFile("archivo", "cualquier.bin", "text/plain", valido.getBytes());
        assertFalse(servicio.subir("admin-1", "hotel-1", ID, sinExtension).url().isBlank());
    }

    private static MockMultipartFile png(int color) throws Exception {
        BufferedImage imagen = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        imagen.setRGB(0, 0, color);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(); ImageIO.write(imagen, "png", bytes);
        return new MockMultipartFile("archivo", "foto.png", "image/png", bytes.toByteArray());
    }
    private final class FirebaseFake implements FotosHotelGateway {
        final Map<String, Map<String, Object>> operaciones = new HashMap<>();
        final List<String> fotos = new ArrayList<>();
        boolean denegado, denegarAlConfirmar; int confirmaciones;
        public List<String> verificarAsignacion(String uid, String hotelId) {
            if (denegado) throw new AccesoNoAutorizadoException("Asignacion ajena");
            return new ArrayList<>(fotos);
        }
        public Map<String, Object> buscarOperacion(String id) { return operaciones.get(id); }
        public Map<String, Object> reservarOperacion(String id, Map<String, Object> datos) {
            return operaciones.computeIfAbsent(id, ignorado -> new HashMap<>(datos));
        }
        public FotoHotelResponse confirmar(String id, Map<String, Object> datos, String url) {
            if (denegarAlConfirmar) throw new AccesoNoAutorizadoException("Cambio la asignacion");
            if (!firma.valida(datos)) throw new AssertionError("URL no firmada");
            if (!fotos.contains(url)) { if (fotos.size() >= 12) throw FotosHotelService.maximo(); fotos.add(url); }
            operaciones.put(id, new HashMap<>(datos)); confirmaciones++;
            return new FotoHotelResponse((String) datos.get("hotelId"), (String) datos.get("solicitudId"), url, fotos);
        }
    }
    private static final class CloudinaryFake implements ProveedorFotoHotel {
        final Set<String> activos = new HashSet<>(); int llamadas; boolean fallarDespuesDeSubir;
        public String publicId(String hotel, String id, String sha) { return "demo/hoteles/" + hotel + "/" + id + "-" + sha; }
        public String guardar(byte[] bytes, String publicId) {
            llamadas++; activos.add(publicId);
            if (fallarDespuesDeSubir) throw new FotoHotelNoDisponibleException();
            return "https://res.cloudinary.com/demo/image/upload/v1/" + publicId + ".png";
        }
    }
}
