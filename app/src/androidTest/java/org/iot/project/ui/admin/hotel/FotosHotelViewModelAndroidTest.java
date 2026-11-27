package org.iot.project.ui.admin.hotel;

import android.net.Uri;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.iot.project.core.ResultCallback;
import org.iot.project.core.UiState;
import org.iot.project.data.repository.FotosHotelRepository;
import org.iot.project.models.Hotel;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** Pruebas de sesión/cola con repositorio falso: no llama a Firebase ni a Cloudinary. */
@RunWith(AndroidJUnit4.class)
public class FotosHotelViewModelAndroidTest {
    @Test public void unaSeleccionRecibidaAntesDeCargarElHotelNoSeAceptaSilenciosamente() {
        principal(() -> {
            Sesion sesion = new Sesion(); FakeRepo repo = new FakeRepo();
            HotelDatosViewModel vm = new HotelDatosViewModel(new SavedStateHandle(), repo, sesion);
            List<Uri> seleccion = List.of(Uri.parse("content://prueba/foto-1"));
            assertFalse(vm.subirFotos(seleccion));
            assertTrue(repo.envios.isEmpty());
            assertFalse(vm.tieneFotosPendientes());
            ((MutableLiveData<UiState<Hotel>>) vm.getHotel()).setValue(UiState.success(hotel()));
            assertTrue(vm.subirFotos(seleccion));
            assertEquals(1, repo.envios.size());
            vm.onCleared();
        });
    }

    @Test public void unResultadoDeOtraSesionNoActualizaLaFichaNiContinuaLaCola() {
        principal(() -> {
            Sesion sesion = new Sesion(); FakeRepo repo = new FakeRepo();
            HotelDatosViewModel vm = crear(new SavedStateHandle(), repo, sesion);
            vm.subirFotos(List.of(Uri.parse("content://prueba/foto-1"), Uri.parse("content://prueba/foto-2")));
            assertTrue(vm.estaEscribiendo());
            sesion.uid = "admin-distinto";
            repo.envios.get(0).callback.onExito(hotel().addFoto("https://example.com/foto-1.jpg"));
            assertEquals(1, repo.envios.size());
            assertTrue(vm.getHotel().getValue().requireData().getFotos().isEmpty());
            assertFalse(vm.estaEscribiendo());
            assertFalse(vm.tieneFotosPendientes());
            assertTrue(vm.getFoto().getValue().isError());
            vm.onCleared();
        });
    }

    @Test public void cambiarHotelMientrasSeEnviaDescartaElResultadoAntiguo() {
        principal(() -> {
            Sesion sesion = new Sesion(); FakeRepo repo = new FakeRepo();
            HotelDatosViewModel vm = crear(new SavedStateHandle(), repo, sesion);
            vm.subirFotos(List.of(Uri.parse("content://prueba/foto-1")));
            sesion.hotel = "hotel-diferente";
            repo.envios.get(0).callback.onError("No se confirmó la respuesta");
            assertFalse(vm.estaEscribiendo());
            assertFalse(vm.tieneFotosPendientes());
            assertEquals("hotel-diferente", vm.getHotelId());
            assertTrue(vm.getFoto().getValue().isError());
            vm.onCleared();
        });
    }

    @Test public void restaurarPausaElEnvioYReintentarUsaElMismoUuidYUri() {
        principal(() -> {
            SavedStateHandle estado = new SavedStateHandle(); Sesion sesion = new Sesion();
            FakeRepo primero = new FakeRepo();
            HotelDatosViewModel anterior = crear(estado, primero, sesion);
            anterior.subirFotos(List.of(Uri.parse("content://prueba/foto-1")));
            Envio envio = primero.envios.get(0);
            anterior.onCleared();
            FakeRepo siguiente = new FakeRepo();
            HotelDatosViewModel restaurado = crear(estado, siguiente, sesion);
            assertTrue(restaurado.tieneFotosPendientes());
            assertFalse(restaurado.estaEscribiendo());
            assertTrue(siguiente.envios.isEmpty());
            restaurado.reintentarFotos();
            assertEquals(envio.id, siguiente.envios.get(0).id);
            assertEquals(envio.uri, siguiente.envios.get(0).uri);
            siguiente.envios.get(0).callback.onExito(hotel().addFoto("https://example.com/foto-1.jpg"));
            assertFalse(restaurado.tieneFotosPendientes());
            assertEquals(1, restaurado.cantidadFotosSubidas());
            restaurado.onCleared();
        });
    }

    @Test public void falloParcialReintentaSoloLaPendienteSinDuplicarLaConfirmada() {
        principal(() -> {
            Sesion sesion = new Sesion(); FakeRepo repo = new FakeRepo();
            HotelDatosViewModel vm = crear(new SavedStateHandle(), repo, sesion);
            vm.subirFotos(List.of(Uri.parse("content://prueba/foto-1"), Uri.parse("content://prueba/foto-2")));
            assertEquals(1, repo.envios.size());
            repo.envios.get(0).callback.onExito(hotel().addFoto("https://example.com/foto-1.jpg"));
            assertEquals(2, repo.envios.size());
            Envio pendiente = repo.envios.get(1);
            pendiente.callback.onError("Resultado sin confirmar");
            assertEquals(1, vm.cantidadFotosSubidas());
            assertFalse(vm.estaEscribiendo());
            vm.reintentarFotos();
            assertEquals(3, repo.envios.size());
            assertEquals(pendiente.id, repo.envios.get(2).id);
            repo.envios.get(2).callback.onExito(hotel().addFoto("https://example.com/foto-1.jpg")
                    .addFoto("https://example.com/foto-2.jpg"));
            assertEquals(2, vm.cantidadFotosSubidas());
            assertFalse(vm.tieneFotosPendientes());
            assertFalse(vm.estaEscribiendo());
            assertTrue(vm.getFoto().getValue().isSuccess());
            vm.onCleared();
        });
    }

    private static void principal(Runnable accion) { InstrumentationRegistry.getInstrumentation().runOnMainSync(accion); }
    @SuppressWarnings("unchecked") private static HotelDatosViewModel crear(SavedStateHandle estado, FakeRepo repo, Sesion sesion) {
        HotelDatosViewModel vm = new HotelDatosViewModel(estado, repo, sesion);
        ((MutableLiveData<UiState<Hotel>>) vm.getHotel()).setValue(UiState.success(hotel()));
        return vm;
    }
    private static Hotel hotel() { return new Hotel("hotel-demo", "Hotel de prueba", "Distrito", "Ciudad"); }
    private static final class Sesion implements HotelDatosViewModel.SesionFotos {
        String uid = "admin-demo", hotel = "hotel-demo";
        public String usuario() { return uid; }
        public String hotel() { return hotel; }
        public boolean esAdministrador() { return uid != null; }
    }
    private static final class Envio {
        final String id; final Uri uri; final ResultCallback<Hotel> callback;
        Envio(String id, Uri uri, ResultCallback<Hotel> callback) { this.id = id; this.uri = uri; this.callback = callback; }
    }
    private static final class FakeRepo implements FotosHotelRepository {
        final List<Envio> envios = new ArrayList<>();
        public void subir(String hotelId, String solicitudId, Uri imagen, ResultCallback<Hotel> callback) {
            assertEquals("hotel-demo", hotelId); envios.add(new Envio(solicitudId, imagen, callback));
        }
    }
}
