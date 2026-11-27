package org.iot.project.ui.superadmin.conductores;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import org.iot.project.core.ResultCallback;
import org.iot.project.data.repository.TaxistasAdminRepository;
import org.iot.project.models.Cuenta;
import org.iot.project.models.Driver;
import org.iot.project.models.Role;
import org.iot.project.models.TaxistaAdministrado;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

/** Prueba selección y callbacks tardíos con LiveData síncrono, sin Android/Firebase/HTTP. */
public class SuperadminConductorViewModelTest {
    private FakeRepositorio repositorio;
    private FakeSesion sesion;
    private SuperadminConductorViewModel viewModel;

    @Before public void preparar() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override public void executeOnDiskIO(Runnable accion) { accion.run(); }
            @Override public void postToMainThread(Runnable accion) { accion.run(); }
            @Override public boolean isMainThread() { return true; }
        });
        repositorio = new FakeRepositorio();
        sesion = new FakeSesion();
        viewModel = new SuperadminConductorViewModel(repositorio, sesion);
    }

    @After public void limpiar() {
        viewModel.onCleared();
        ArchTaskExecutor.getInstance().setDelegate(null);
    }

    @Test public void seleccionaElIdSolicitadoEnVezDeLaPrimeraCard() {
        viewModel.abrir("9");
        viewModel.iniciar();
        TaxistaAdministrado esperado = taxista("9");
        repositorio.ultima().onExito(Arrays.asList(taxista("7"), esperado));
        assertSame(esperado, viewModel.getContenido().getValue().requireData());
    }

    @Test public void cambiarDeConductorInvalidaRespuestaAnterior() {
        viewModel.abrir("7");
        viewModel.iniciar();
        ResultCallback<List<TaxistaAdministrado>> anterior = repositorio.ultima();
        viewModel.abrir("9");
        anterior.onExito(Arrays.asList(taxista("7")));
        assertTrue(viewModel.getContenido().getValue().isLoading());
        repositorio.ultima().onExito(Arrays.asList(taxista("9")));
        assertEquals("9", viewModel.getContenido().getValue().requireData().getId());
    }

    @Test public void cerrarSesionNoRevelaRespuestaTardia() {
        viewModel.abrir("7");
        viewModel.iniciar();
        ResultCallback<List<TaxistaAdministrado>> anterior = repositorio.ultima();
        sesion.actual.setValue(null);
        anterior.onExito(Arrays.asList(taxista("7")));
        assertTrue(viewModel.getContenido().getValue().isError());
        assertNull(viewModel.getContenido().getValue().getData());
    }

    @Test public void noExisteNoSustituyeConOtroConductor() {
        viewModel.abrir("9");
        viewModel.iniciar();
        repositorio.ultima().onExito(Arrays.asList(taxista("7")));
        assertTrue(viewModel.getContenido().getValue().isError());
        assertNull(viewModel.getContenido().getValue().getData());
    }

    @Test public void pantallaDetenidaIgnoraLecturaYRecargaAlVolver() {
        viewModel.abrir("7");
        viewModel.iniciar();
        ResultCallback<List<TaxistaAdministrado>> anterior = repositorio.ultima();
        viewModel.detener();
        anterior.onExito(Arrays.asList(taxista("7")));
        assertTrue(viewModel.getContenido().getValue().isLoading());
        viewModel.iniciar();
        assertEquals(2, repositorio.lecturas.size());
        repositorio.ultima().onExito(Arrays.asList(taxista("7")));
        assertTrue(viewModel.getContenido().getValue().isSuccess());
    }

    @Test public void idInvalidoYRolDistintoNoConsultanLaApi() {
        viewModel.abrir("../9");
        viewModel.iniciar();
        assertTrue(repositorio.lecturas.isEmpty());
        assertTrue(viewModel.getContenido().getValue().isError());
        sesion.actual.setValue(new Cuenta(Role.CLIENTE, "cliente", "Cliente", "cliente@example.com"));
        viewModel.abrir("9");
        assertTrue(repositorio.lecturas.isEmpty());
        assertTrue(viewModel.getContenido().getValue().isError());
    }

    private static TaxistaAdministrado taxista(String id) {
        return new TaxistaAdministrado(new Driver(id, "Ana", "Pérez"), false, true);
    }

    private static final class FakeSesion implements SuperadminConductoresViewModel.SesionAdmin {
        final MutableLiveData<Cuenta> actual = new MutableLiveData<>(
                new Cuenta(Role.SUPERADMIN, "sa-demo", "Superadmin", "admin@example.com"));
        @Override public LiveData<Cuenta> cambios() { return actual; }
        @Override public String uid() { return actual.getValue() == null ? null : actual.getValue().getIdentidadId(); }
        @Override public boolean esSuperadmin() {
            return actual.getValue() != null && actual.getValue().getRol() == Role.SUPERADMIN;
        }
    }

    private static final class FakeRepositorio implements TaxistasAdminRepository {
        final List<ResultCallback<List<TaxistaAdministrado>>> lecturas = new ArrayList<>();
        ResultCallback<List<TaxistaAdministrado>> ultima() { return lecturas.get(lecturas.size() - 1); }
        @Override public void listar(ResultCallback<List<TaxistaAdministrado>> callback) { lecturas.add(callback); }
        @Override public void cambiarHabilitacion(String id, boolean habilitado, ResultCallback<TaxistaAdministrado> callback) {
            fail("La ficha no modifica aprobaciones");
        }
        @Override public void cambiarCuenta(String id, boolean activa, ResultCallback<TaxistaAdministrado> callback) {
            fail("La ficha no modifica cuentas");
        }
    }
}
