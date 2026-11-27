package org.iot.project.ui.admin.habitaciones;

import android.net.Uri;
import androidx.lifecycle.SavedStateHandle;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.iot.project.core.ResultCallback;
import org.iot.project.data.repository.FotosHabitacionRepository;
import org.iot.project.models.Room;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class FotosHabitacionViewModelAndroidTest {
    @Test public void unaHabitacionDebeEstarGuardadaYPermiteHastaCuatro() {
        principal(() -> {
            Repo repo = new Repo(); Sesion sesion = new Sesion();
            FotosHabitacionViewModel vm = new FotosHabitacionViewModel(new SavedStateHandle(), repo, sesion);
            assertFalse(vm.subir(List.of(Uri.parse("content://fotos/1"))));
            vm.preparar(room());
            assertFalse(vm.subir(List.of(Uri.parse("content://fotos/1"), Uri.parse("content://fotos/2"),
                    Uri.parse("content://fotos/3"), Uri.parse("content://fotos/4"), Uri.parse("content://fotos/5"))));
            assertTrue(repo.envios.isEmpty());
            assertTrue(vm.subir(List.of(Uri.parse("content://fotos/1"))));
            assertEquals("cuarto", repo.envios.get(0).room);
            vm.onCleared();
        });
    }
    @Test public void reintentarUnFalloParcialConservaUuidYHabitacion() {
        principal(() -> {
            Repo repo = new Repo(); FotosHabitacionViewModel vm = crear(new SavedStateHandle(), repo, new Sesion());
            vm.subir(List.of(Uri.parse("content://fotos/1"), Uri.parse("content://fotos/2")));
            repo.envios.get(0).callback.onExito(room().addFoto("https://example.com/1.jpg"));
            Envio segunda = repo.envios.get(1); segunda.callback.onError("Sin respuesta");
            assertTrue(vm.pendientes()); assertFalse(vm.enviando());
            vm.reintentar();
            assertEquals(segunda.id, repo.envios.get(2).id);
            assertEquals(segunda.uri, repo.envios.get(2).uri);
            assertEquals(segunda.room, repo.envios.get(2).room);
            repo.envios.get(2).callback.onExito(room().addFoto("https://example.com/1.jpg").addFoto("https://example.com/2.jpg"));
            assertFalse(vm.pendientes()); assertEquals(2, vm.disponibles()); vm.onCleared();
        });
    }
    @Test public void otraCuentaNoActualizaLasFotosNiContinuaLaCola() {
        principal(() -> {
            Repo repo = new Repo(); Sesion sesion = new Sesion(); FotosHabitacionViewModel vm = crear(new SavedStateHandle(), repo, sesion);
            vm.subir(List.of(Uri.parse("content://fotos/1"), Uri.parse("content://fotos/2")));
            sesion.usuario = "otro-admin";
            repo.envios.get(0).callback.onExito(room().addFoto("https://example.com/1.jpg"));
            assertEquals(1, repo.envios.size()); assertNull(vm.getHabitacion().getValue());
            assertFalse(vm.pendientes()); vm.onCleared();
        });
    }
    @Test public void restaurarNoReenviaYUsaElMismoUuidTrasConfirmarElDestino() {
        principal(() -> {
            SavedStateHandle guardado = new SavedStateHandle(); Sesion sesion = new Sesion(); Repo antes = new Repo();
            FotosHabitacionViewModel vieja = crear(guardado, antes, sesion);
            vieja.subir(List.of(Uri.parse("content://fotos/1"))); Envio envio = antes.envios.get(0); vieja.onCleared();
            Repo despues = new Repo(); FotosHabitacionViewModel nueva = crear(guardado, despues, sesion);
            assertTrue(nueva.pendientes()); assertFalse(nueva.enviando()); assertTrue(despues.envios.isEmpty());
            nueva.reintentar(); assertEquals(envio.id, despues.envios.get(0).id); nueva.onCleared();
        });
    }
    @Test public void unaConfirmacionDeOtraHabitacionDejaLaOperacionPendiente() {
        principal(() -> {
            Repo repo = new Repo(); FotosHabitacionViewModel vm = crear(new SavedStateHandle(), repo, new Sesion());
            vm.subir(List.of(Uri.parse("content://fotos/1")));
            repo.envios.get(0).callback.onExito(new Room("otro", "hotel", "Doble", 10));
            assertTrue(vm.pendientes()); assertFalse(vm.enviando());
            assertEquals("cuarto", vm.getHabitacion().getValue().getId()); vm.onCleared();
        });
    }
    @Test public void cambiarDeHabitacionInvalidaElCallbackAnterior() {
        principal(() -> {
            Repo repo = new Repo(); FotosHabitacionViewModel vm = crear(new SavedStateHandle(), repo, new Sesion());
            vm.subir(List.of(Uri.parse("content://fotos/1")));
            vm.preparar(new Room("segundo-cuarto", "hotel", "Simple", 50));
            repo.envios.get(0).callback.onExito(room().addFoto("https://example.com/1.jpg"));
            assertEquals("segundo-cuarto", vm.getHabitacion().getValue().getId());
            assertTrue(vm.getHabitacion().getValue().getFotos().isEmpty()); assertFalse(vm.pendientes()); vm.onCleared();
        });
    }
    @Test public void otraCuentaNoPuedeIniciarSubidasConLaHabitacionEnMemoria() {
        principal(() -> {
            Repo repo = new Repo(); Sesion sesion = new Sesion(); FotosHabitacionViewModel vm = crear(new SavedStateHandle(), repo, sesion);
            sesion.usuario = "otro-admin";
            assertFalse(vm.subir(List.of(Uri.parse("content://fotos/1"))));
            assertTrue(repo.envios.isEmpty()); vm.onCleared();
        });
    }
    private static FotosHabitacionViewModel crear(SavedStateHandle guardado, Repo repo, Sesion sesion) {
        FotosHabitacionViewModel vm = new FotosHabitacionViewModel(guardado, repo, sesion); vm.preparar(room()); return vm;
    }
    private static Room room() { return new Room("cuarto", "hotel", "Doble", 100); }
    private static void principal(Runnable trabajo) { InstrumentationRegistry.getInstrumentation().runOnMainSync(trabajo); }
    private static class Sesion implements FotosHabitacionViewModel.Sesion {
        String usuario = "admin";
        public String uid() { return usuario; } public String hotel() { return "hotel"; } public boolean administrador() { return true; }
    }
    private static class Repo implements FotosHabitacionRepository {
        final List<Envio> envios = new ArrayList<>();
        public void subir(String hotel, String room, String id, Uri uri, ResultCallback<Room> callback) { envios.add(new Envio(room, id, uri, callback)); }
    }
    private static class Envio {
        final String room, id; final Uri uri; final ResultCallback<Room> callback;
        Envio(String room, String id, Uri uri, ResultCallback<Room> callback) { this.room = room; this.id = id; this.uri = uri; this.callback = callback; }
    }
}
