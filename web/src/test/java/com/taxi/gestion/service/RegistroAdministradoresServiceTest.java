package com.taxi.gestion.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taxi.gestion.dto.request.RegistrarAdministradorRequest;
import com.taxi.gestion.exception.AccesoNoAutorizadoException;
import com.taxi.gestion.exception.ConflictoEstadoException;
import com.taxi.gestion.exception.RecursoDuplicadoException;
import com.taxi.gestion.exception.ReglaNegocioException;
import com.taxi.gestion.exception.RegistroAdministradorNoDisponibleException;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RegistroAdministradoresServiceTest {
    private static final String ID = "123e4567-e89b-12d3-a456-426614174000";
    private static final String UID = "adminhotel_123e4567e89b12d3a456426614174000";
    private final Memoria firebase = new Memoria();
    private final FirmaAltaAdministrador firmas = new FirmaAltaAdministrador("solo-pruebas-no-credencial-".repeat(2));
    private final RegistroAdministradoresService servicio = new RegistroAdministradoresService(firebase, firmas);

    @Test void creaAuthDeshabilitadoPerfilAdminYActivaDespuesSinGuardarContrasena() {
        var respuesta = servicio.registrar(request(), "sa-1");
        assertEquals(UID, respuesta.id());
        assertEquals("ADMIN_HOTEL", respuesta.rol());
        assertTrue(respuesta.activo()); assertNull(respuesta.hotelId());
        assertEquals(1, firebase.creadas); assertEquals(1, firebase.perfilesCreados); assertEquals(1, firebase.activadas);
        assertTrue(firebase.cuentas.get(UID).altaCompleta());
        assertFalse(firebase.cuentas.get(UID).deshabilitada());
        assertEquals("sa-1", firebase.perfiles.get(UID).get("creadoPor"));
        assertEquals("ADMIN_HOTEL", firebase.perfiles.get(UID).get("rol"));
        assertTrue(firmas.valida(firebase.solicitudes.get(ID)));
        for (var datos : new Map[]{firebase.perfiles.get(UID), firebase.solicitudes.get(ID)}) {
            assertFalse(datos.containsKey("contrasena")); assertFalse(datos.containsKey("password"));
            assertFalse(datos.containsKey("passwordHash"));
        }
    }

    @Test void reintentarNoDuplicaCuentaNiCambiaLaContrasena() {
        var primero = servicio.registrar(request(), "sa-1");
        RegistrarAdministradorRequest repetido = request(); repetido.setContrasena("Otra-Contrasena-De-Prueba1");
        var segundo = servicio.registrar(repetido, "sa-1");
        assertEquals(primero, segundo);
        assertEquals(1, firebase.creadas); assertEquals(1, firebase.activadas);
        assertEquals("Contrasena-Para-Test1", firebase.passwordInicial);
    }

    @Test void falloDePerfilConservaAuthDeshabilitadoYElMismoIdPermiteCompletarlo() {
        firebase.fallarPerfil = true;
        assertThrows(RegistroAdministradorNoDisponibleException.class, () -> servicio.registrar(request(), "sa-1"));
        assertTrue(firebase.cuentas.get(UID).deshabilitada()); assertFalse(firebase.perfiles.containsKey(UID));
        assertTrue(servicio.registrar(request(), "sa-1").activo());
        assertEquals(1, firebase.creadas); assertEquals(1, firebase.activadas);
    }

    @Test void respuestaDeActivacionPerdidaSeRecuperaSinNuevaCuentaONuevaActivacion() {
        firebase.perderActivacion = true;
        assertThrows(RegistroAdministradorNoDisponibleException.class, () -> servicio.registrar(request(), "sa-1"));
        assertFalse(firebase.cuentas.get(UID).deshabilitada());
        assertTrue(servicio.registrar(request(), "sa-1").activo());
        assertEquals(1, firebase.activadas); assertEquals(1, firebase.creadas);
    }

    @Test void falloDeMarcaFinalNoDuplicaNiRepiteLaActivacion() {
        firebase.fallarCompletar = true;
        assertThrows(RegistroAdministradorNoDisponibleException.class, () -> servicio.registrar(request(), "sa-1"));
        assertTrue(Boolean.TRUE.equals(firebase.perfiles.get(UID).get("altaCompleta")));
        assertTrue(servicio.registrar(request(), "sa-1").activo());
        assertEquals(1, firebase.creadas); assertEquals(1, firebase.activadas);
    }

    @Test void documentoFirestoreReescritoNoReactivaUnaCuentaYaCompletada() {
        servicio.registrar(request(), "sa-1");
        var cuenta = firebase.cuentas.get(UID);
        firebase.cuentas.put(UID, new RegistroAdministradoresGateway.Cuenta(UID, cuenta.email(), cuenta.nombre(),
                true, ID, "sa-1", true));
        firebase.perfiles.get(UID).put("altaCompleta", false);
        assertFalse(servicio.registrar(request(), "sa-1").activo());
        assertEquals(1, firebase.activadas);
    }

    @Test void otraPersonaODatosDistintosNoPuedenReutilizarSolicitud() {
        servicio.registrar(request(), "sa-1");
        assertThrows(ConflictoEstadoException.class, () -> servicio.registrar(request(), "sa-2"));
        var distintos = request(); distintos.setNombres("Otra persona");
        assertThrows(ConflictoEstadoException.class, () -> servicio.registrar(distintos, "sa-1"));
        assertEquals(1, firebase.creadas); assertEquals(1, firebase.activadas);
    }

    @Test void noConfiaEnReservasForjadasOModificadasDesdeFirestore() {
        firebase.solicitudes.put(ID, new HashMap<>(Map.of("uid", UID, "creadoPor", "sa-1")));
        assertThrows(ConflictoEstadoException.class, () -> servicio.registrar(request(), "sa-1"));
        assertEquals(0, firebase.creadas);
        firebase.solicitudes.clear();
        servicio.registrar(request(), "sa-1");
        firebase.solicitudes.get(ID).put("creadoPor", "sa-2");
        assertThrows(ConflictoEstadoException.class, () -> servicio.registrar(request(), "sa-2"));
        assertEquals(1, firebase.creadas);
    }

    @Test void uidExistenteSinReservaNuncaSePromueve() {
        firebase.cuentas.put(UID, new RegistroAdministradoresGateway.Cuenta(UID, "ana@example.test", "Ana Perez", true, null, null, false));
        assertThrows(ConflictoEstadoException.class, () -> servicio.registrar(request(), "sa-1"));
        assertTrue(firebase.solicitudes.isEmpty()); assertTrue(firebase.perfiles.isEmpty());
        assertEquals(0, firebase.activadas);
    }

    @Test void correoExistenteDeClienteNoSeConvierteEnAdministrador() {
        firebase.cuentas.put("cliente", new RegistroAdministradoresGateway.Cuenta("cliente", "ana@example.test", "Ana", false, null, null, false));
        assertThrows(RecursoDuplicadoException.class, () -> servicio.registrar(request(), "sa-1"));
        assertEquals(1, firebase.cuentas.size()); assertTrue(firebase.perfiles.isEmpty());
        assertEquals(0, firebase.activadas);
    }

    @Test void perfilPreexistenteIncompatibleNoSeSobrescribe() {
        firebase.perfiles.put(UID, new HashMap<>(Map.of("rol", "CLIENTE", "activo", true)));
        assertThrows(ConflictoEstadoException.class, () -> servicio.registrar(request(), "sa-1"));
        assertEquals("CLIENTE", firebase.perfiles.get(UID).get("rol")); assertEquals(0, firebase.activadas);
    }

    @Test void perfilInicialReescritoConOtroHotelNoHabilitaAuth() {
        firebase.fallarPerfil = true;
        assertThrows(RegistroAdministradorNoDisponibleException.class, () -> servicio.registrar(request(), "sa-1"));
        firebase.perfiles.put(UID, new HashMap<>(Map.of("nombres", "Ana", "apellidos", "Perez",
                "email", "ana@example.test", "telefono", "123456789", "rol", "ADMIN_HOTEL", "activo", true,
                "creadoPor", "sa-1", "altaSolicitudId", ID, "hotelId", "hotel-ajeno")));
        assertThrows(ConflictoEstadoException.class, () -> servicio.registrar(request(), "sa-1"));
        assertTrue(firebase.cuentas.get(UID).deshabilitada()); assertEquals(0, firebase.activadas);
    }

    @Test void validaActorUUIDYNombresAntesDeCrearDatos() {
        assertThrows(AccesoNoAutorizadoException.class, () -> servicio.registrar(request(), " "));
        var invalido = request(); invalido.setSolicitudId("1-2-3-4-5");
        assertThrows(ReglaNegocioException.class, () -> servicio.registrar(invalido, "sa-1"));
        invalido.setSolicitudId(ID); invalido.setNombres(" ");
        assertThrows(ReglaNegocioException.class, () -> servicio.registrar(invalido, "sa-1"));
        assertTrue(firebase.solicitudes.isEmpty());
    }

    @Test void dtoNoSerializaLaContrasenaNiLaIncluyeEnToString() throws Exception {
        assertFalse(new ObjectMapper().writeValueAsString(request()).contains("contrasena"));
        assertFalse(request().toString().contains("Contrasena-Para-Test1"));
    }

    static RegistrarAdministradorRequest request() {
        var request = new RegistrarAdministradorRequest(); request.setSolicitudId(ID);
        request.setNombres(" Ana "); request.setApellidos("Perez");
        request.setEmail("ANA@example.test"); request.setTelefono(" 123456789 ");
        request.setContrasena("Contrasena-Para-Test1"); return request;
    }

    static class Memoria implements RegistroAdministradoresGateway {
        final Map<String, Map<String, Object>> solicitudes = new HashMap<>(), perfiles = new HashMap<>();
        final Map<String, Cuenta> cuentas = new HashMap<>();
        int creadas, perfilesCreados, activadas;
        boolean fallarPerfil, perderActivacion, fallarCompletar;
        String passwordInicial;
        public Map<String, Object> buscarSolicitud(String id) { return solicitudes.get(id); }
        public Map<String, Object> reservarSolicitud(String id, Map<String, Object> datos) {
            solicitudes.putIfAbsent(id, new HashMap<>(datos)); return solicitudes.get(id);
        }
        public Cuenta buscarCuenta(String uid) { return cuentas.get(uid); }
        public Cuenta crearCuenta(String uid, String nombre, String email, String password) {
            if (cuentas.values().stream().anyMatch(cuenta -> cuenta.email().equals(email))) throw new RecursoDuplicadoException("Correo existente");
            creadas++; passwordInicial = password;
            Cuenta cuenta = new Cuenta(uid, email, nombre, true, null, null, false); cuentas.put(uid, cuenta); return cuenta;
        }
        public Cuenta asociarCuenta(String uid, String solicitud, String actor) {
            var actual = cuentas.get(uid);
            Cuenta cuenta = new Cuenta(uid, actual.email(), actual.nombre(), actual.deshabilitada(), solicitud, actor, false);
            cuentas.put(uid, cuenta); return cuenta;
        }
        public Map<String, Object> buscarPerfil(String uid) { return perfiles.get(uid); }
        public Map<String, Object> crearPerfil(String uid, Map<String, Object> datos) {
            if (fallarPerfil) { fallarPerfil = false; throw new RegistroAdministradorNoDisponibleException(); }
            perfilesCreados++; perfiles.putIfAbsent(uid, new HashMap<>(datos)); return perfiles.get(uid);
        }
        public Cuenta activarCuenta(String uid, String solicitud, String actor) {
            assertTrue(perfiles.containsKey(uid)); activadas++;
            var actual = cuentas.get(uid);
            Cuenta cuenta = new Cuenta(uid, actual.email(), actual.nombre(), false, solicitud, actor, actual.altaCompleta());
            cuentas.put(uid, cuenta);
            if (perderActivacion) { perderActivacion = false; throw new RegistroAdministradorNoDisponibleException(); }
            return cuenta;
        }
        public void completarCuenta(String uid, String solicitud, String actor) {
            if (fallarCompletar) { fallarCompletar = false; throw new RegistroAdministradorNoDisponibleException(); }
            var actual = cuentas.get(uid);
            cuentas.put(uid, new Cuenta(uid, actual.email(), actual.nombre(), actual.deshabilitada(), solicitud, actor, true));
        }
        public void completarPerfil(String uid) { perfiles.get(uid).put("altaCompleta", true); }
    }
}
