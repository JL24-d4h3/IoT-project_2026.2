package org.iot.project.ui.superadmin.hoteles;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;

import org.iot.project.core.UiState;
import org.iot.project.models.Hotel;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class AltaHotelUbicacionTest {
    @Before public void ejecutarEnHiloPrincipal() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override public void executeOnDiskIO(Runnable accion) { accion.run(); }
            @Override public void postToMainThread(Runnable accion) { accion.run(); }
            @Override public boolean isMainThread() { return true; }
        });
    }

    @After public void limpiar() { ArchTaskExecutor.getInstance().setDelegate(null); }

    @Test public void borradorSinSeleccionNoGuardaCoordenadasInventadas() {
        AltaHotelViewModel modelo = new AltaHotelViewModel(new SavedStateHandle());
        assertNull(modelo.getUbicacion().getValue());
        modelo.registrar("Hotel", "Lima", "Miraflores", "Dirección de prueba", -12.1, -77.0);
        assertTrue(modelo.getAlta().getValue().isError());
    }

    @Test public void conservaPuntoConfirmadoEIdentidadDelBorradorAlRestaurar() {
        SavedStateHandle estado = new SavedStateHandle();
        AltaHotelViewModel original = new AltaHotelViewModel(estado);
        assertTrue(original.elegirUbicacion(-12.123456789, -77.123456789));
        Map<String, Object> restaurado = new HashMap<>();
        for (String clave : estado.keys()) restaurado.put(clave, estado.get(clave));
        SavedStateHandle nuevoEstado = new SavedStateHandle(restaurado);
        AltaHotelViewModel nuevo = new AltaHotelViewModel(nuevoEstado);
        assertEquals(-12.123456789, nuevo.getUbicacion().getValue().latitud, 0d);
        assertEquals(-77.123456789, nuevo.getUbicacion().getValue().longitud, 0d);
        assertEquals(estado.<String>get("hotelBorradorId"), nuevoEstado.<String>get("hotelBorradorId"));
    }

    @Test public void rechazaCoordenadasInvalidasSinPerderLaSeleccionAnterior() {
        AltaHotelViewModel modelo = new AltaHotelViewModel(new SavedStateHandle());
        assertTrue(modelo.elegirUbicacion(-12d, -77d));
        for (double[] punto : new double[][]{{Double.NaN, -77}, {-12, Double.POSITIVE_INFINITY},
                {91, -77}, {-12, -181}, {0, 0}}) {
            assertFalse(modelo.elegirUbicacion(punto[0], punto[1]));
            assertEquals(-12d, modelo.getUbicacion().getValue().latitud, 0d);
            assertEquals(-77d, modelo.getUbicacion().getValue().longitud, 0d);
        }
        modelo.registrar("Hotel", "Lima", "Miraflores", "Dirección de prueba", -13, -77);
        assertTrue(modelo.getAlta().getValue().isError());
    }

    @Test public void unaSeleccionTardiaNoCambiaElPuntoDeUnAltaEnCurso() {
        AltaHotelViewModel modelo = new AltaHotelViewModel(new SavedStateHandle());
        assertTrue(modelo.elegirUbicacion(-12, -77));
        ((MutableLiveData<UiState<Hotel>>) modelo.getAlta()).setValue(UiState.loading());
        assertFalse(modelo.elegirUbicacion(-13, -76));
        assertEquals(-12d, modelo.getUbicacion().getValue().latitud, 0d);
        assertEquals(-77d, modelo.getUbicacion().getValue().longitud, 0d);
    }
}
