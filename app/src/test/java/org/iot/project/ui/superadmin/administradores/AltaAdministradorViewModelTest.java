package org.iot.project.ui.superadmin.administradores;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import org.iot.project.core.ResultCallback;
import org.iot.project.data.repository.AdministradoresRegistroRepository;
import org.iot.project.models.Cuenta;
import org.iot.project.models.NuevoAdministrador;
import org.iot.project.models.Role;
import org.iot.project.models.User;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.Assert.*;

/** Idempotencia y aislamiento de sesión sin Firebase, HTTP ni persistencia Android. */
public class AltaAdministradorViewModelTest {
    private static final String PASSWORD = "Fixture-Pass-2026!";
    private FakeRepositorio repositorio;
    private FakeSesion sesion;
    private AltaAdministradorViewModel viewModel;

    @Before public void preparar() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override public void executeOnDiskIO(Runnable accion) { accion.run(); }
            @Override public void postToMainThread(Runnable accion) { accion.run(); }
            @Override public boolean isMainThread() { return true; }
        });
        repositorio = new FakeRepositorio();
        sesion = new FakeSesion();
        viewModel = new AltaAdministradorViewModel(repositorio, sesion);
    }

    @After public void limpiar() {
        viewModel.onCleared();
        ArchTaskExecutor.getInstance().setDelegate(null);
    }

    @Test public void unReintentoTrasErrorReutilizaElMismoUuidYLosMismosDatos() {
        registrar("Elena", PASSWORD);
        String primero = repositorio.ultima().id;
        assertEquals(primero, UUID.fromString(primero).toString());
        repositorio.ultima().respuesta.onError("Respuesta de red no confirmada");
        assertFalse(viewModel.estaEnviando());
        registrar(" Elena ", PASSWORD);
        assertEquals(2, repositorio.solicitudes.size());
        assertEquals(primero, repositorio.ultima().id);
        assertEquals("Elena", repositorio.ultima().datos.nombres);
        assertEquals(PASSWORD, repositorio.ultima().datos.getContrasena());
    }

    @Test public void cambiarLosDatosOCambiarLaContrasenaGeneraUnNuevoUuid() {
        registrar("Elena", PASSWORD);
        String original = repositorio.ultima().id;
        repositorio.ultima().respuesta.onError("No confirmado");
        registrar("María", PASSWORD);
        String cambiado = repositorio.ultima().id;
        assertNotEquals(original, cambiado);
        repositorio.ultima().respuesta.onError("No confirmado");
        registrar("María", PASSWORD + "2");
        assertNotEquals(cambiado, repositorio.ultima().id);
    }

    @Test public void noHaceDobleEnvioMientrasEsperaNiDespuesDeConfirmar() {
        registrar("Elena", PASSWORD);
        assertTrue(viewModel.estaEnviando());
        registrar("Elena", PASSWORD);
        registrar("María", PASSWORD);
        assertEquals(1, repositorio.solicitudes.size());
        repositorio.ultima().respuesta.onExito(creada());
        assertTrue(viewModel.getResultado().getValue().isSuccess());
        assertFalse(viewModel.estaEnviando());
        registrar("Elena", PASSWORD);
        assertEquals(1, repositorio.solicitudes.size());
    }

    @Test public void cerrarSesionDescartaUnExitoQueLlegaDespues() {
        registrar("Elena", PASSWORD);
        ResultCallback<User> anterior = repositorio.ultima().respuesta;
        sesion.actual.setValue(null);
        anterior.onExito(creada());
        assertNull(viewModel.getResultado().getValue());
        assertFalse(viewModel.estaEnviando());
        registrar("Elena", PASSWORD);
        assertEquals(1, repositorio.solicitudes.size());
        assertTrue(viewModel.getResultado().getValue().isError());
    }

    @Test public void otraSesionNoHeredaLaSolicitudNiElResultadoDelSuperadminAnterior() {
        registrar("Elena", PASSWORD);
        FakeRepositorio.Solicitud anterior = repositorio.ultima();
        sesion.actual.setValue(new Cuenta(Role.SUPERADMIN, "sa-otro", "Otro", "otro@example.com"));
        registrar("Elena", PASSWORD);
        assertNotEquals(anterior.id, repositorio.ultima().id);
        anterior.respuesta.onExito(creada());
        assertTrue(viewModel.estaEnviando());
        assertTrue(viewModel.getResultado().getValue().isLoading());
        repositorio.ultima().respuesta.onExito(creada());
        assertTrue(viewModel.getResultado().getValue().isSuccess());
    }

    @Test public void noRetieneLaContrasenaNiElFormularioEnElViewModel() throws Exception {
        registrar("Elena", PASSWORD);
        comprobarSinContrasena();
        repositorio.ultima().respuesta.onError("No confirmado");
        comprobarSinContrasena();
    }

    @Test public void datosInvalidosORolAjenoNoLlamanAlServidor() {
        registrar("", PASSWORD);
        assertTrue(viewModel.getResultado().getValue().isError());
        assertFalse(viewModel.estaEnviando());
        assertTrue(repositorio.solicitudes.isEmpty());
        sesion.actual.setValue(new Cuenta(Role.CLIENTE, "cliente-demo", "Cliente", "cliente@example.com"));
        registrar("Elena", PASSWORD);
        assertTrue(viewModel.getResultado().getValue().isError());
        assertTrue(repositorio.solicitudes.isEmpty());
    }

    private void registrar(String nombre, String password) {
        viewModel.registrar(nombre, "García", "admin@example.com", "+51999123456", password, password);
    }

    private void comprobarSinContrasena() throws Exception {
        // Protege el límite entre el formulario efímero y el estado que sobrevive a una rotación.
        for (Field campo : AltaAdministradorViewModel.class.getDeclaredFields()) {
            if (Modifier.isStatic(campo.getModifiers())) continue;
            campo.setAccessible(true);
            Object valor = campo.get(viewModel);
            assertFalse("El ViewModel no debe retener el formulario", valor instanceof NuevoAdministrador);
            if (valor instanceof String) assertFalse("El estado no debe retener la contraseña", ((String) valor).contains(PASSWORD));
        }
    }

    private static User creada() {
        User user = new User("uid-demo", "Elena", "García", Role.ADMIN_HOTEL);
        user.setEmail("admin@example.com");
        return user;
    }

    private static final class FakeSesion implements AltaAdministradorViewModel.Sesion {
        final MutableLiveData<Cuenta> actual = new MutableLiveData<>(
                new Cuenta(Role.SUPERADMIN, "sa-demo", "Superadmin", "sa@example.com"));
        @Override public String uid() {
            return actual.getValue() != null && actual.getValue().getRol() == Role.SUPERADMIN
                    ? actual.getValue().getIdentidadId() : null;
        }
        @Override public LiveData<Cuenta> cambios() { return actual; }
    }

    private static final class FakeRepositorio implements AdministradoresRegistroRepository {
        static final class Solicitud {
            final String id;
            final NuevoAdministrador datos;
            final ResultCallback<User> respuesta;
            Solicitud(String id, NuevoAdministrador datos, ResultCallback<User> respuesta) {
                this.id = id; this.datos = datos; this.respuesta = respuesta;
            }
        }
        final List<Solicitud> solicitudes = new ArrayList<>();
        @Override public void registrar(String id, NuevoAdministrador datos, ResultCallback<User> callback) {
            solicitudes.add(new Solicitud(id, datos, callback));
        }
        Solicitud ultima() { return solicitudes.get(solicitudes.size() - 1); }
    }
}
