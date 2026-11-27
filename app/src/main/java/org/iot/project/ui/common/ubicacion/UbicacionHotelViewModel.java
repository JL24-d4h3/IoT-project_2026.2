package org.iot.project.ui.common.ubicacion;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;
import org.iot.project.core.UiState;
import org.iot.project.data.ubicacion.GeocodificadorHotel;
import org.iot.project.models.UbicacionHotel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Estado del selector: mover el marcador no escribe el hotel ni cambia la ubicación del dispositivo. */
public final class UbicacionHotelViewModel extends ViewModel {
    private final SavedStateHandle guardado;
    private final GeocodificadorHotel geocodificador;
    private final MutableLiveData<UbicacionHotel> seleccion = new MutableLiveData<>();
    private final MutableLiveData<UiState<List<UbicacionHotel>>> busqueda = new MutableLiveData<>();
    private final MutableLiveData<Boolean> resolviendo = new MutableLiveData<>(false);
    private final MutableLiveData<String> aviso = new MutableLiveData<>();
    private long consulta, punto;
    private boolean cerrado;

    UbicacionHotelViewModel(SavedStateHandle guardado, GeocodificadorHotel geocodificador) {
        this.guardado = guardado;
        this.geocodificador = geocodificador;
        Double latitud = guardado.get("latitud"), longitud = guardado.get("longitud");
        if (latitud != null && longitud != null && UbicacionHotel.coordenadasValidas(latitud, longitud)) {
            seleccion.setValue(new UbicacionHotel(latitud, longitud, texto("direccion"), texto("ciudad"), texto("distrito")));
        }
    }

    public void iniciar(double latitud, double longitud, String consultaInicial) {
        if (Boolean.TRUE.equals(guardado.get("inicializado"))) return;
        guardado.set("inicializado", true);
        guardado.set("consulta", consultaInicial == null ? "" : consultaInicial.trim());
        if (seleccion.getValue() == null && UbicacionHotel.coordenadasValidas(latitud, longitud)) {
            guardar(new UbicacionHotel(latitud, longitud, "", "", ""));
        }
    }

    public LiveData<UbicacionHotel> getSeleccion() { return seleccion; }
    public LiveData<UiState<List<UbicacionHotel>>> getBusqueda() { return busqueda; }
    public LiveData<Boolean> getResolviendo() { return resolviendo; }
    public LiveData<String> getAviso() { return aviso; }
    public String getConsulta() { return texto("consulta"); }
    public void escribirConsulta(String entrada) {
        String nueva = entrada == null ? "" : entrada;
        if (nueva.equals(texto("consulta"))) return;
        guardado.set("consulta", nueva);
        consulta++;
        busqueda.setValue(null);
    }

    public void buscar(String entrada) {
        if (cerrado) return;
        String texto = entrada == null ? "" : entrada.trim();
        escribirConsulta(texto);
        long actual = ++consulta;
        if (texto.length() < 3 || texto.length() > 200) {
            busqueda.setValue(UiState.error("Escribe una ciudad o dirección de 3 a 200 caracteres."));
            return;
        }
        aviso.setValue(null);
        busqueda.setValue(UiState.loading());
        geocodificador.buscar(texto, new GeocodificadorHotel.Respuesta() {
            @Override public void exito(List<UbicacionHotel> lugares) {
                if (cerrado || actual != consulta) return;
                List<UbicacionHotel> datos = lugares == null ? Collections.emptyList() : new ArrayList<>(lugares);
                busqueda.setValue(datos.isEmpty() ? UiState.empty() : UiState.success(datos));
            }
            @Override public void error(String mensaje) {
                if (!cerrado && actual == consulta) busqueda.setValue(UiState.error(mensaje));
            }
        });
    }

    public void seleccionarResultado(UbicacionHotel lugar) {
        UiState<List<UbicacionHotel>> resultados = busqueda.getValue();
        if (cerrado || resultados == null || !resultados.isSuccess() || !resultados.requireData().contains(lugar)) return;
        consulta++; punto++;
        resolviendo.setValue(false);
        busqueda.setValue(null);
        aviso.setValue(null);
        guardar(lugar);
    }

    public void seleccionarPunto(double latitud, double longitud) {
        if (cerrado || !UbicacionHotel.coordenadasValidas(latitud, longitud)) return;
        consulta++;
        long actual = ++punto;
        busqueda.setValue(null);
        aviso.setValue(null);
        guardar(new UbicacionHotel(latitud, longitud, "", "", ""));
        resolviendo.setValue(true);
        geocodificador.direccion(latitud, longitud, new GeocodificadorHotel.Respuesta() {
            @Override public void exito(List<UbicacionHotel> lugares) {
                if (cerrado || actual != punto) return;
                resolviendo.setValue(false);
                if (lugares != null && !lugares.isEmpty()) {
                    UbicacionHotel direccion = lugares.get(0);
                    // La búsqueda inversa añade texto; nunca desplaza el punto elegido.
                    guardar(new UbicacionHotel(latitud, longitud, direccion.direccion, direccion.ciudad, direccion.distrito));
                } else sinDireccion();
            }
            @Override public void error(String mensaje) {
                if (cerrado || actual != punto) return;
                resolviendo.setValue(false);
                sinDireccion();
            }
        });
    }

    public boolean puedeConfirmar() {
        UiState<List<UbicacionHotel>> resultados = busqueda.getValue();
        return !cerrado && seleccion.getValue() != null && !Boolean.TRUE.equals(resolviendo.getValue())
                && (resultados == null || (!resultados.isLoading() && !resultados.isSuccess()));
    }

    private void sinDireccion() {
        aviso.setValue("Punto seleccionado. Revisa la ciudad y la dirección en el formulario; no pudimos obtenerlas automáticamente.");
    }

    private void guardar(UbicacionHotel lugar) {
        guardado.set("latitud", lugar.latitud); guardado.set("longitud", lugar.longitud);
        guardado.set("direccion", lugar.direccion); guardado.set("ciudad", lugar.ciudad); guardado.set("distrito", lugar.distrito);
        seleccion.setValue(lugar);
    }
    private String texto(String clave) { String valor = guardado.get(clave); return valor == null ? "" : valor; }
    @Override protected void onCleared() { cerrado = true; consulta++; punto++; }
}
