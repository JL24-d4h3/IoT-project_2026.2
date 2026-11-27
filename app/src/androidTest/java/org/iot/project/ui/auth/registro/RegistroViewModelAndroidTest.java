package org.iot.project.ui.auth.registro;

import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.lifecycle.SavedStateHandle;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.iot.project.core.ResultCallback;
import org.iot.project.data.repository.AccesoRepository;
import org.iot.project.models.Cuenta;
import org.iot.project.models.Role;
import org.iot.project.models.User;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class RegistroViewModelAndroidTest {
    @Test public void noCreaUnaCuentaSinFotoNiConDatosIncompletos() {
        principal(() -> {
            Acceso acceso = new Acceso(); RegistroViewModel vm = new RegistroViewModel(new SavedStateHandle(), acceso);
            vm.registrar(completo(), "SoloPrueba42");
            assertTrue(vm.getAlta().getValue().isError()); assertTrue(acceso.envios.isEmpty());
            assertFalse(vm.seleccionarFoto(Uri.parse("file:///foto.jpg")));
            assertTrue(vm.seleccionarFoto(Uri.parse("content://fotos/1")));
            User usuario = completo(); usuario.setTelefono(""); vm.registrar(usuario, "SoloPrueba42");
            assertTrue(vm.getAlta().getValue().isError()); assertTrue(acceso.envios.isEmpty());
        });
    }
    @Test public void enviaLosDatosCompletosYBloqueaSolicitudesDuplicadas() {
        principal(() -> {
            Acceso acceso = new Acceso(); SavedStateHandle guardado = new SavedStateHandle();
            RegistroViewModel vm = new RegistroViewModel(guardado, acceso);
            vm.seleccionarFoto(Uri.parse("content://fotos/1")); vm.fechaNacimiento("2000-02-29");
            vm.registrar(completo(), "SoloPrueba42"); vm.registrar(completo(), "SoloPrueba42");
            assertEquals(1, acceso.envios.size()); assertTrue(vm.estaCargando());
            Envio envio = acceso.envios.get(0);
            assertEquals("DNI", envio.usuario.getTipoDocumento()); assertEquals("00123456", envio.usuario.getNumeroDocumento());
            assertEquals("2000-02-29", envio.usuario.getFechaNacimiento()); assertEquals("Calle Lima 123", envio.usuario.getDireccion());
            assertEquals("content://fotos/1", envio.foto.toString());
            for (String clave : guardado.keys()) assertNotEquals("SoloPrueba42", guardado.get(clave));
            assertFalse(vm.seleccionarFoto(Uri.parse("content://fotos/2")));
        });
    }
    @Test public void reintentoDeFotoConservaUuidYNoMuestraExitoAntesDeConfirmarse() {
        principal(() -> {
            Acceso acceso = new Acceso(); RegistroViewModel vm = new RegistroViewModel(new SavedStateHandle(), acceso);
            vm.seleccionarFoto(Uri.parse("content://fotos/1")); vm.registrar(completo(), "SoloPrueba42");
            Envio primero = acceso.envios.get(0); primero.callback.onError("Foto pendiente. Reintenta.");
            assertTrue(vm.getAlta().getValue().isError()); vm.registrar(completo(), "SoloPrueba42");
            assertEquals(primero.id, acceso.envios.get(1).id);
            assertEquals(primero.foto, acceso.envios.get(1).foto);
            acceso.envios.get(1).callback.onExito(new Cuenta(Role.CLIENTE, "uid", "Ana López", "cliente@example.test"));
            assertTrue(vm.getAlta().getValue().isSuccess());
        });
    }
    @Test public void restauracionConservaFechaFotoEIdSinEnviarPasswordNiCrearCuenta() {
        principal(() -> {
            SavedStateHandle guardado = new SavedStateHandle(); Acceso acceso = new Acceso();
            RegistroViewModel primera = new RegistroViewModel(guardado, acceso);
            primera.seleccionarFoto(Uri.parse("content://fotos/1")); primera.fechaNacimiento("2000-02-29");
            primera.registrar(completo(), "SoloPrueba42"); acceso.envios.get(0).callback.onError("Sin conexión");
            String id = acceso.envios.get(0).id; primera.onCleared();
            Acceso nuevo = new Acceso(); RegistroViewModel restaurada = new RegistroViewModel(guardado, nuevo);
            assertEquals("content://fotos/1", restaurada.foto()); assertEquals("2000-02-29", restaurada.fechaNacimiento());
            assertTrue(nuevo.envios.isEmpty()); assertFalse(restaurada.estaCargando());
            restaurada.registrar(completo(), "SoloPrueba42"); assertEquals(id, nuevo.envios.get(0).id);
        });
    }
    @Test public void elegirOtraFotoUsaUnaOperacionNueva() {
        principal(() -> {
            Acceso acceso = new Acceso(); RegistroViewModel vm = new RegistroViewModel(new SavedStateHandle(), acceso);
            vm.seleccionarFoto(Uri.parse("content://fotos/1")); vm.registrar(completo(), "SoloPrueba42");
            Envio primero = acceso.envios.get(0); primero.callback.onError("Sin conexión");
            vm.seleccionarFoto(Uri.parse("content://fotos/2")); vm.registrar(completo(), "SoloPrueba42");
            assertNotEquals(primero.id, acceso.envios.get(1).id);
        });
    }
    @Test public void callbacksViejosNoRestauranUnRegistroDescartado() {
        principal(() -> {
            Acceso acceso = new Acceso(); RegistroViewModel vm = new RegistroViewModel(new SavedStateHandle(), acceso);
            vm.seleccionarFoto(Uri.parse("content://fotos/1")); vm.registrar(completo(), "SoloPrueba42");
            vm.limpiarAlta(); acceso.envios.get(0).callback.onExito(new Cuenta(Role.CLIENTE, "uid", "Ana", "cliente@example.test"));
            assertNull(vm.getAlta().getValue()); assertNull(vm.foto()); assertNull(vm.fechaNacimiento());
        });
    }
    private static void principal(Runnable tarea) { InstrumentationRegistry.getInstrumentation().runOnMainSync(tarea); }
    private static User completo() {
        User usuario = new User("", "Ana María", "López", Role.CLIENTE).withDocumento("DNI", "00123456").withNacimiento("2000-02-29");
        usuario.setEmail("cliente@example.test"); usuario.setTelefono("999123456"); usuario.setDireccion("Calle Lima 123"); return usuario;
    }
    private static final class Envio {
        final User usuario; final Uri foto; final String id; final ResultCallback<Cuenta> callback;
        Envio(User usuario, Uri foto, String id, ResultCallback<Cuenta> callback) {
            this.usuario = usuario; this.foto = foto; this.id = id; this.callback = callback;
        }
    }
    private static final class Acceso implements AccesoRepository {
        final List<Envio> envios = new ArrayList<>();
        @Override public void registrarConFoto(@NonNull User usuario, @NonNull String password, @NonNull Uri foto,
                                               @NonNull String id, @NonNull ResultCallback<Cuenta> callback) { envios.add(new Envio(usuario, foto, id, callback)); }
        @Override public void registrar(@NonNull User usuario, @NonNull String password, @NonNull ResultCallback<Cuenta> callback) { throw new AssertionError("Registro sin foto"); }
        @Override public void iniciarSesion(@NonNull String email, @NonNull String password, @NonNull ResultCallback<Cuenta> callback) { throw new UnsupportedOperationException(); }
        @Override public void recuperarContrasena(@NonNull String email, @NonNull ResultCallback<String> callback) { throw new UnsupportedOperationException(); }
        @Override public void restaurarSesion(@NonNull ResultCallback<Cuenta> callback) { throw new UnsupportedOperationException(); }
        @Override public void cerrarSesion() { }
    }
}
