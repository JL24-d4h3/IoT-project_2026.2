package org.iot.project.test;

import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import org.iot.project.core.ResultCallback;
import org.iot.project.core.SessionManager;
import org.iot.project.data.firebase.FirebaseAccesoRepository;
import org.iot.project.data.repository.FotosClienteRepository;
import org.iot.project.models.Cuenta;
import org.iot.project.models.Role;
import org.iot.project.models.User;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import static org.junit.Assert.*;

/** Auth/Firestore reales locales y uploader falso: nunca publica fotos o datos en producción. */
@RunWith(AndroidJUnit4.class)
public class RegistroClienteFirestoreAndroidTest {
    private static final String PASSWORD = "RegistroLocal42!";
    private static final Uri FOTO = Uri.parse("content://registro-prueba/foto-1");
    private FirebaseFirestore db;
    private Uploader uploader;
    private FirebaseAccesoRepository acceso;
    private User usuario;
    private String solicitud;

    @Before public void preparar() throws Exception {
        FirebaseEmulatorApplication.exigirProyectoDemo();
        db = FirebaseFirestore.getInstance();
        Tasks.await(db.enableNetwork(), 15, TimeUnit.SECONDS);
        principal(() -> { SessionManager.cerrarSesion(); FirebaseAuth.getInstance().signOut(); });
        uploader = new Uploader(); acceso = new FirebaseAccesoRepository(uploader);
        solicitud = UUID.randomUUID().toString();
        usuario = new User("", "Ana", "Pérez", Role.CLIENTE);
        usuario.withDocumento("DNI", "12345678").withNacimiento("2001-02-03");
        usuario.setEmail("registro-" + UUID.randomUUID() + "@example.test");
        usuario.setTelefono("+51 999 888 777"); usuario.setDireccion("Av. Prueba 123");
    }
    @After public void cerrar() {
        principal(() -> { acceso.cerrarSesion(); SessionManager.cerrarSesion(); });
    }

    @Test public void altaGuardaTodosLosCamposYFotoAntesDeConfirmar() throws Exception {
        Cuenta cuenta = exito(cb -> acceso.registrarConFoto(usuario, PASSWORD, FOTO, solicitud, cb));
        assertEquals(Role.CLIENTE, cuenta.getRol()); assertEquals(uploader.uids.get(0), cuenta.getIdentidadId());
        DocumentSnapshot perfil = perfil(cuenta.getIdentidadId());
        assertEquals("Ana", perfil.get("nombres")); assertEquals("Pérez", perfil.get("apellidos"));
        assertEquals("DNI", perfil.get("tipoDocumento")); assertEquals("12345678", perfil.get("numeroDocumento"));
        assertEquals("2001-02-03", perfil.get("fechaNacimiento")); assertEquals(usuario.getEmail(), perfil.get("email"));
        assertEquals("+51 999 888 777", perfil.get("telefono")); assertEquals("Av. Prueba 123", perfil.get("direccion"));
        assertEquals(Uploader.URL, perfil.get("fotoUrl")); assertEquals(true, perfil.get("registroCompleto"));
        assertEquals(solicitud, perfil.get("solicitudRegistroFoto")); assertNull(FirebaseAuth.getInstance().getCurrentUser());
        Cuenta login = exito(cb -> acceso.iniciarSesion(usuario.getEmail(), PASSWORD, cb));
        assertEquals(cuenta.getIdentidadId(), login.getIdentidadId());
    }

    @Test public void falloDeFotoSeRetomaConElMismoUidSinDuplicarLaCuenta() throws Exception {
        uploader.fallar = true;
        assertTrue(error(cb -> acceso.registrarConFoto(usuario, PASSWORD, FOTO, solicitud, cb)).contains("pendiente"));
        String uid = uploader.uids.get(0); assertEquals(false, perfil(uid).get("registroCompleto"));
        assertNull(FirebaseAuth.getInstance().getCurrentUser());
        uploader.fallar = false;
        Cuenta cuenta = exito(cb -> acceso.registrarConFoto(usuario, PASSWORD, FOTO, solicitud, cb));
        assertEquals(uid, cuenta.getIdentidadId()); assertEquals(List.of(uid, uid), uploader.uids);
        assertEquals(List.of(solicitud, solicitud), uploader.solicitudes);
    }

    @Test public void unPerfilPendienteNoPuedeEntrarPorElLoginNormal() throws Exception {
        uploader.fallar = true;
        error(cb -> acceso.registrarConFoto(usuario, PASSWORD, FOTO, solicitud, cb));
        assertTrue(error(cb -> acceso.iniciarSesion(usuario.getEmail(), PASSWORD, cb)).contains("pendiente"));
        assertNull(FirebaseAuth.getInstance().getCurrentUser());
        assertEquals(false, perfil(uploader.uids.get(0)).get("registroCompleto"));
    }

    @Test public void unaCuentaCompletaNoSeSobrescribeDesdeRegistro() throws Exception {
        Cuenta cuenta = exito(cb -> acceso.registrarConFoto(usuario, PASSWORD, FOTO, solicitud, cb));
        usuario.setNombres("Nombre cambiado"); usuario.setDireccion("Otro domicilio");
        String nuevoId = UUID.randomUUID().toString();
        assertTrue(error(cb -> acceso.registrarConFoto(usuario, PASSWORD, FOTO, nuevoId, cb)).contains("ya está registrada"));
        assertEquals("Ana", perfil(cuenta.getIdentidadId()).get("nombres"));
        assertEquals("Av. Prueba 123", perfil(cuenta.getIdentidadId()).get("direccion"));
        assertEquals(1, uploader.uids.size());
    }

    @Test public void pendientePermiteCorregirDatosYSeleccionarOtraFoto() throws Exception {
        uploader.fallar = true; error(cb -> acceso.registrarConFoto(usuario, PASSWORD, FOTO, solicitud, cb));
        String uid = uploader.uids.get(0); String nuevaSolicitud = UUID.randomUUID().toString();
        usuario.setDireccion("Domicilio corregido"); uploader.fallar = false;
        Cuenta cuenta = exito(cb -> acceso.registrarConFoto(usuario, PASSWORD,
                Uri.parse("content://registro-prueba/foto-2"), nuevaSolicitud, cb));
        assertEquals(uid, cuenta.getIdentidadId()); assertEquals(nuevaSolicitud, perfil(uid).get("solicitudRegistroFoto"));
        assertEquals("Domicilio corregido", perfil(uid).get("direccion")); assertEquals(2, uploader.uids.size());
    }

    @Test public void respuestaPerdidaTrasGuardarSeConfirmaSinOtraSubidaNiCambiarPerfil() throws Exception {
        uploader.respuestaPerdida = true;
        error(cb -> acceso.registrarConFoto(usuario, PASSWORD, FOTO, solicitud, cb));
        String uid = uploader.uids.get(0); assertEquals(true, perfil(uid).get("registroCompleto"));
        usuario.setDireccion("No debe cambiar");
        Cuenta cuenta = exito(cb -> acceso.registrarConFoto(usuario, PASSWORD, FOTO, solicitud, cb));
        assertEquals(uid, cuenta.getIdentidadId()); assertEquals(1, uploader.uids.size());
        assertEquals("Av. Prueba 123", perfil(uid).get("direccion"));
    }

    @Test public void contrasenaIncorrectaNoRetomaNiModificaElPendiente() throws Exception {
        uploader.fallar = true; error(cb -> acceso.registrarConFoto(usuario, PASSWORD, FOTO, solicitud, cb));
        String uid = uploader.uids.get(0); usuario.setDireccion("No debe cambiar");
        error(cb -> acceso.registrarConFoto(usuario, "OtraClave42!", FOTO, UUID.randomUUID().toString(), cb));
        assertEquals("Av. Prueba 123", perfil(uid).get("direccion")); assertEquals(1, uploader.uids.size());
        assertEquals(false, perfil(uid).get("registroCompleto"));
    }

    private DocumentSnapshot perfil(String uid) throws Exception {
        return Tasks.await(db.collection("usuarios").document(uid).get(Source.SERVER), 15, TimeUnit.SECONDS);
    }
    private final class Uploader implements FotosClienteRepository {
        static final String URL = "https://res.cloudinary.com/demo/image/upload/perfil-fixture.jpg";
        final List<String> uids = new ArrayList<>(), solicitudes = new ArrayList<>();
        boolean fallar, respuestaPerdida;
        @Override public void subir(String uid, String solicitudId, Uri foto, ResultCallback<String> callback) {
            uids.add(uid); solicitudes.add(solicitudId);
            if (fallar) { callback.onError("Fallo de red simulado"); return; }
            db.collection("usuarios").document(uid).update(Map.of("fotoUrl", URL, "registroCompleto", true))
                    .addOnSuccessListener(ignorado -> {
                        if (respuestaPerdida) callback.onError("Respuesta perdida simulada");
                        else callback.onExito(URL);
                    }).addOnFailureListener(fallo -> callback.onError("Fallo de fixture local"));
        }
    }
    private static void principal(Runnable accion) { InstrumentationRegistry.getInstrumentation().runOnMainSync(accion); }
    private static Cuenta exito(Consumer<ResultCallback<Cuenta>> accion) throws Exception {
        Espera espera = new Espera(); principal(() -> accion.accept(espera)); espera.esperar();
        assertNull(espera.error); assertNotNull(espera.cuenta); return espera.cuenta;
    }
    private static String error(Consumer<ResultCallback<Cuenta>> accion) throws Exception {
        Espera espera = new Espera(); principal(() -> accion.accept(espera)); espera.esperar();
        assertNull(espera.cuenta); assertNotNull(espera.error); return espera.error;
    }
    private static final class Espera implements ResultCallback<Cuenta> {
        final CountDownLatch fin = new CountDownLatch(1); volatile Cuenta cuenta; volatile String error;
        @Override public void onExito(@NonNull Cuenta dato) { cuenta = dato; fin.countDown(); }
        @Override public void onError(@NonNull String mensaje) { error = mensaje; fin.countDown(); }
        void esperar() throws Exception { assertTrue("El registro no respondió", fin.await(25, TimeUnit.SECONDS)); }
    }
}
