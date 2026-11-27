package org.iot.project.ui.common.ubicacion;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;
import androidx.lifecycle.SavedStateHandle;

import org.iot.project.data.ubicacion.GeocodificadorHotel;
import org.iot.project.models.UbicacionHotel;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

/** Selección y respuestas fuera de orden sin mapas, red ni datos Firebase. */
public final class UbicacionHotelViewModelTest {
    private final List<UbicacionHotelViewModel> creados = new ArrayList<>();
    private FakeGeocodificador proveedor;
    private SavedStateHandle guardado;
    private UbicacionHotelViewModel viewModel;

    @Before public void preparar() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override public void executeOnDiskIO(Runnable accion) { accion.run(); }
            @Override public void postToMainThread(Runnable accion) { accion.run(); }
            @Override public boolean isMainThread() { return true; }
        });
        proveedor = new FakeGeocodificador();
        guardado = new SavedStateHandle();
        viewModel = crear(guardado);
    }

    @After public void limpiar() {
        for (UbicacionHotelViewModel modelo : creados) modelo.onCleared();
        ArchTaskExecutor.getInstance().setDelegate(null);
    }

    @Test public void sinCoordenadasNoSeleccionaLimaNiNingunPuntoImplicito() {
        viewModel.iniciar(Double.NaN, Double.NaN, "  Lima  ");
        assertNull(viewModel.getSeleccion().getValue());
        assertFalse(viewModel.puedeConfirmar());
        assertEquals("Lima", viewModel.getConsulta());
        assertTrue(proveedor.busquedas.isEmpty());
        assertTrue(proveedor.inversas.isEmpty());
        UbicacionHotelViewModel sinPunto = crear(new SavedStateHandle());
        sinPunto.iniciar(0d, 0d, "");
        assertNull(sinPunto.getSeleccion().getValue());
    }

    @Test public void conservaSoloResultadosActualesYExigeElegirUnoAntesDeConfirmar() {
        viewModel.iniciar(-12d, -77d, "");
        assertTrue(viewModel.puedeConfirmar());
        viewModel.buscar("Lima");
        GeocodificadorHotel.Respuesta anterior = proveedor.ultimaBusqueda();
        viewModel.buscar("Cusco");
        UbicacionHotel lima = lugar(-12.1d, -77.1d, "Lima");
        anterior.exito(List.of(lima));
        assertTrue(viewModel.getBusqueda().getValue().isLoading());
        assertFalse(viewModel.puedeConfirmar());
        UbicacionHotel cusco = lugar(-13.5d, -71.9d, "Cusco");
        proveedor.ultimaBusqueda().exito(List.of(cusco));
        viewModel.seleccionarResultado(lima);
        assertEquals(-12d, viewModel.getSeleccion().getValue().latitud, 0d);
        assertFalse(viewModel.puedeConfirmar());
        viewModel.seleccionarResultado(cusco);
        assertSame(cusco, viewModel.getSeleccion().getValue());
        assertTrue(viewModel.puedeConfirmar());
        anterior.error("Respuesta vieja");
        assertSame(cusco, viewModel.getSeleccion().getValue());
        assertNull(viewModel.getBusqueda().getValue());
    }

    @Test public void direccionInversaEnriqueceSoloElPuntoVigenteSinDesplazarlo() {
        viewModel.seleccionarPunto(-12d, -77d);
        GeocodificadorHotel.Respuesta anterior = proveedor.ultimaInversa();
        viewModel.seleccionarPunto(-13d, -72d);
        assertTrue(viewModel.getResolviendo().getValue());
        assertFalse(viewModel.puedeConfirmar());
        anterior.exito(List.of(lugar(-12.2d, -77.2d, "Dirección antigua")));
        assertEquals(-13d, viewModel.getSeleccion().getValue().latitud, 0d);
        assertTrue(viewModel.getResolviendo().getValue());
        proveedor.ultimaInversa().exito(List.of(lugar(-13.9d, -72.9d, "Dirección vigente")));
        UbicacionHotel punto = viewModel.getSeleccion().getValue();
        assertEquals(-13d, punto.latitud, 0d);
        assertEquals(-72d, punto.longitud, 0d);
        assertEquals("Dirección vigente", punto.direccion);
        assertFalse(viewModel.getResolviendo().getValue());
        assertTrue(viewModel.puedeConfirmar());
    }

    @Test public void fallosODireccionVaciaPermitenConfirmarElPuntoSinInventarTextos() {
        viewModel.seleccionarPunto(-12d, -77d);
        proveedor.ultimaInversa().error("Sin conexión");
        assertTrue(viewModel.puedeConfirmar());
        assertNotNull(viewModel.getAviso().getValue());
        assertEquals("", viewModel.getSeleccion().getValue().direccion);
        viewModel.seleccionarPunto(-13d, -72d);
        proveedor.ultimaInversa().exito(List.of());
        assertTrue(viewModel.puedeConfirmar());
        assertEquals("", viewModel.getSeleccion().getValue().ciudad);
        assertEquals("", viewModel.getSeleccion().getValue().distrito);
    }

    @Test public void nuevaInstanciaRestauraPuntoDireccionYConsultaSinReaplicarSemilla() {
        viewModel.iniciar(Double.NaN, Double.NaN, "Lima");
        viewModel.buscar("Miraflores");
        UbicacionHotel esperado = new UbicacionHotel(-12.1d, -77.03d, "Av. Larco 123", "Lima", "Miraflores");
        proveedor.ultimaBusqueda().exito(List.of(esperado));
        viewModel.seleccionarResultado(esperado);
        viewModel.escribirConsulta("Arequipa");
        viewModel.onCleared();
        UbicacionHotelViewModel restaurado = crear(guardado);
        restaurado.iniciar(-16d, -71d, "Otra semilla");
        UbicacionHotel punto = restaurado.getSeleccion().getValue();
        assertEquals(esperado.latitud, punto.latitud, 0d);
        assertEquals(esperado.longitud, punto.longitud, 0d);
        assertEquals(esperado.direccion, punto.direccion);
        assertEquals(esperado.ciudad, punto.ciudad);
        assertEquals(esperado.distrito, punto.distrito);
        assertEquals("Arequipa", restaurado.getConsulta());
        assertTrue(restaurado.puedeConfirmar());
    }

    @Test public void consultasInvalidasNoConsumenElProveedorEInvalidanUnaBusquedaAnterior() {
        for (String consulta : new String[]{null, "  ", "Li", "x".repeat(201)}) {
            viewModel.buscar(consulta);
            assertTrue(viewModel.getBusqueda().getValue().isError());
        }
        assertTrue(proveedor.busquedas.isEmpty());
        viewModel.buscar("Lima");
        GeocodificadorHotel.Respuesta anterior = proveedor.ultimaBusqueda();
        viewModel.buscar("Li");
        anterior.exito(List.of(lugar(-12d, -77d, "Lima")));
        assertTrue(viewModel.getBusqueda().getValue().isError());
        assertNull(viewModel.getSeleccion().getValue());
    }

    @Test public void editarConsultaDescartaRespuestasYResultadosDelTextoAnterior() {
        viewModel.buscar("Lima");
        GeocodificadorHotel.Respuesta anterior = proveedor.ultimaBusqueda();
        UbicacionHotel lima = lugar(-12d, -77d, "Lima");
        viewModel.escribirConsulta("Cusco");
        anterior.exito(List.of(lima));
        assertNull(viewModel.getBusqueda().getValue());
        viewModel.buscar("Lima");
        proveedor.ultimaBusqueda().exito(List.of(lima));
        viewModel.escribirConsulta("Arequipa");
        viewModel.seleccionarResultado(lima);
        assertNull(viewModel.getSeleccion().getValue());
        assertFalse(viewModel.puedeConfirmar());
    }

    @Test public void cerrarSelectorDescartaRespuestasDeBusquedaYDireccionTodaviaPendientes() {
        viewModel.seleccionarPunto(-12d, -77d);
        GeocodificadorHotel.Respuesta inversa = proveedor.ultimaInversa();
        viewModel.buscar("Cusco");
        GeocodificadorHotel.Respuesta busqueda = proveedor.ultimaBusqueda();
        viewModel.onCleared();
        inversa.exito(List.of(lugar(-13d, -72d, "No debe aparecer")));
        busqueda.exito(List.of(lugar(-13d, -72d, "Tampoco")));
        assertEquals(-12d, viewModel.getSeleccion().getValue().latitud, 0d);
        assertEquals("", viewModel.getSeleccion().getValue().direccion);
        assertTrue(viewModel.getBusqueda().getValue().isLoading());
        assertFalse(viewModel.puedeConfirmar());
        viewModel.buscar("Arequipa");
        assertEquals(1, proveedor.busquedas.size());
    }

    private UbicacionHotelViewModel crear(SavedStateHandle estado) {
        UbicacionHotelViewModel modelo = new UbicacionHotelViewModel(estado, proveedor);
        creados.add(modelo);
        return modelo;
    }

    private static UbicacionHotel lugar(double latitud, double longitud, String direccion) {
        return new UbicacionHotel(latitud, longitud, direccion, "", "");
    }

    private static final class FakeGeocodificador implements GeocodificadorHotel {
        final List<Respuesta> busquedas = new ArrayList<>();
        final List<Respuesta> inversas = new ArrayList<>();
        @Override public boolean disponible() { return true; }
        @Override public void buscar(String consulta, Respuesta respuesta) { busquedas.add(respuesta); }
        @Override public void direccion(double latitud, double longitud, Respuesta respuesta) { inversas.add(respuesta); }
        Respuesta ultimaBusqueda() { return busquedas.get(busquedas.size() - 1); }
        Respuesta ultimaInversa() { return inversas.get(inversas.size() - 1); }
    }
}
