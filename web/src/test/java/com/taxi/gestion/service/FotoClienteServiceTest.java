package com.taxi.gestion.service;

import com.taxi.gestion.dto.response.FotoClienteResponse;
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

class FotoClienteServiceTest {
    private static final String ID = "123e4567-e89b-12d3-a456-426614174000";
    private final FirmaFotoCliente firma = new FirmaFotoCliente("clave-sintetica-solo-pruebas-clientes");
    private final FirebaseFake firebase = new FirebaseFake();
    private final CloudinaryFake cloudinary = new CloudinaryFake();
    private final FotoClienteService servicio = new FotoClienteService(firebase, cloudinary, firma, new ValidadorImagen());

    @Test void completaElRegistroYReintentarNoSubeNiCambiaLaFoto() throws Exception {
        var creada = subir(png(1));
        assertEquals("cliente", creada.usuarioId()); assertEquals(ID, creada.solicitudId());
        assertEquals(creada.url(), firebase.perfil("cliente").get("fotoUrl"));
        assertEquals(true, firebase.perfil("cliente").get("registroCompleto"));
        assertEquals(creada, subir(png(1)));
        assertEquals(1, cloudinary.llamadas); assertEquals(1, firebase.mutaciones);
        assertTrue(firma.valida(firebase.operaciones.values().iterator().next()));
    }
    @Test void mismoUuidYOtraImagenSeRechazaAntesDeCloudinary() throws Exception {
        subir(png(1));
        assertThrows(ConflictoEstadoException.class, () -> subir(png(2)));
        assertEquals(1, cloudinary.llamadas);
    }
    @Test void elUidDelTokenDefineRecursoYOperacionAunConElMismoUuid() throws Exception {
        var primera = subir(png(1));
        var segunda = servicio.subir("otro-cliente", ID, png(1));
        assertNotEquals(primera.url(), segunda.url());
        assertEquals("otro-cliente", segunda.usuarioId()); assertEquals(2, firebase.operaciones.size());
    }
    @Test void perfilNoClienteInactivoOMarcadorAjenoNoSube() throws Exception {
        firebase.denegado = true;
        assertThrows(AccesoNoAutorizadoException.class, () -> subir(png(1)));
        firebase.denegado = false; firebase.perfil("cliente").put("solicitudRegistroFoto", "otro-id");
        assertThrows(ConflictoEstadoException.class, () -> subir(png(1)));
        assertTrue(firebase.operaciones.isEmpty()); assertEquals(0, cloudinary.llamadas);
    }
    @Test void unPerfilCompletoNoPuedeIniciarOtraOperacionDeRegistro() throws Exception {
        firebase.perfil("cliente").put("registroCompleto", true);
        assertThrows(ConflictoEstadoException.class, () -> subir(png(1)));
        assertTrue(firebase.operaciones.isEmpty()); assertEquals(0, cloudinary.llamadas);
    }
    @Test void laFirmaImpideForjarUidUrlYEstadoDeConfirmacion() throws Exception {
        subir(png(1));
        var op = firebase.operaciones.values().iterator().next();
        var original = new HashMap<>(op);
        for (var cambio : Map.<String, Object>of("uid", "ajeno", "url", "https://example.test/forjada.jpg", "completa", false).entrySet()) {
            op.clear(); op.putAll(original); op.put(cambio.getKey(), cambio.getValue());
            assertFalse(firma.valida(op));
            assertThrows(ConflictoEstadoException.class, () -> subir(png(1)));
        }
        assertEquals(1, cloudinary.llamadas);
    }
    @Test void falloAmbiguoDeCloudinaryReutilizaElMismoRecurso() throws Exception {
        cloudinary.fallar = true;
        assertThrows(FotoHotelNoDisponibleException.class, () -> subir(png(1)));
        assertFalse((Boolean) firebase.perfil("cliente").get("registroCompleto"));
        cloudinary.fallar = false; subir(png(1));
        assertEquals(1, cloudinary.activos.size()); assertEquals(1, firebase.mutaciones);
    }
    @Test void revalidaPerfilAlConfirmarYNoActivaUnaCuentaDeshabilitada() throws Exception {
        firebase.denegarAlConfirmar = true;
        assertThrows(AccesoNoAutorizadoException.class, () -> subir(png(1)));
        assertFalse((Boolean) firebase.perfil("cliente").get("registroCompleto"));
        assertEquals(0, firebase.mutaciones);
        firebase.denegarAlConfirmar = false; subir(png(1));
        assertEquals(1, cloudinary.activos.size()); assertEquals(1, firebase.mutaciones);
    }
    @Test void unReintentoNoRestauraUnaFotoQueCambioFueraDeLaOperacion() throws Exception {
        subir(png(1)); firebase.perfil("cliente").put("fotoUrl", "https://example.test/otra.jpg");
        assertThrows(ConflictoEstadoException.class, () -> subir(png(1)));
        assertEquals(1, cloudinary.llamadas); assertEquals(1, firebase.mutaciones);
    }
    @Test void rechazaImagenFalsaGrandeOParametrosInvalidos() {
        for (byte[] bytes : new byte[][]{new byte[0], "falso".getBytes(), new byte[5 * 1024 * 1024 + 1]})
            assertThrows(ReglaNegocioException.class, () -> subir(new MockMultipartFile("archivo", bytes)));
        assertThrows(ReglaNegocioException.class, () -> servicio.subir("../ajeno", ID, png(1)));
        assertThrows(ReglaNegocioException.class, () -> servicio.subir("cliente", "no-uuid", png(1)));
        assertEquals(0, cloudinary.llamadas);
    }
    private FotoClienteResponse subir(MockMultipartFile imagen) { return servicio.subir("cliente", ID, imagen); }
    private static MockMultipartFile png(int color) throws Exception {
        var imagen = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB); imagen.setRGB(0, 0, color);
        var bytes = new ByteArrayOutputStream(); ImageIO.write(imagen, "png", bytes);
        return new MockMultipartFile("archivo", "foto.png", "image/png", bytes.toByteArray());
    }
    private final class FirebaseFake implements FotoClienteGateway {
        final Map<String, Map<String, Object>> perfiles = new HashMap<>(), operaciones = new HashMap<>();
        boolean denegado, denegarAlConfirmar; int mutaciones;
        Map<String, Object> perfil(String uid) {
            return perfiles.computeIfAbsent(uid, ignorado -> new HashMap<>(Map.of("registroCompleto", false, "solicitudRegistroFoto", ID)));
        }
        public Map<String, Object> verificarCliente(String uid, String solicitud) {
            if (denegado) throw new AccesoNoAutorizadoException("Perfil no autorizado");
            if (!solicitud.equals(perfil(uid).get("solicitudRegistroFoto"))) throw new ConflictoEstadoException("Solicitud ajena");
            return new HashMap<>(perfil(uid));
        }
        public Map<String, Object> buscarOperacion(String id) { return operaciones.get(id); }
        public Map<String, Object> reservarOperacion(String id, Map<String, Object> datos) {
            return operaciones.computeIfAbsent(id, ignorado -> new HashMap<>(datos));
        }
        public FotoClienteResponse confirmar(String id, Map<String, Object> datos, String url) {
            if (denegarAlConfirmar) throw new AccesoNoAutorizadoException("Cuenta deshabilitada");
            if (!firma.valida(datos)) throw new AssertionError("Operacion no firmada");
            var perfil = perfil((String) datos.get("uid"));
            if (Boolean.TRUE.equals(perfil.get("registroCompleto"))) {
                if (!url.equals(perfil.get("fotoUrl"))) throw new ConflictoEstadoException("La fotografia cambio");
            } else {
                perfil.put("fotoUrl", url); perfil.put("registroCompleto", true);
                operaciones.put(id, new HashMap<>(datos)); mutaciones++;
            }
            return new FotoClienteResponse((String) datos.get("uid"), (String) datos.get("solicitudId"), url);
        }
    }
    private static final class CloudinaryFake implements ProveedorFotoHotel {
        final Set<String> activos = new HashSet<>(); int llamadas; boolean fallar;
        public String publicId(String destino, String solicitud, String sha) { return "demo/" + destino + "/" + solicitud + "-" + sha; }
        public String guardar(byte[] bytes, String id) {
            llamadas++; activos.add(id);
            if (fallar) throw new FotoHotelNoDisponibleException();
            return "https://res.cloudinary.com/demo/image/upload/v1/" + id + ".png";
        }
    }
}
