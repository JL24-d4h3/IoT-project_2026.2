package org.iot.project.ui.common.ubicacion;

import android.app.Dialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.AbstractSavedStateViewModelFactory;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.GoogleMapOptions;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import org.iot.project.R;
import org.iot.project.core.UiState;
import org.iot.project.data.ubicacion.GeocodificadorAndroid;
import org.iot.project.databinding.SheetUbicacionHotelBinding;
import org.iot.project.models.UbicacionHotel;
import org.iot.project.utils.InsetUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** Selector común de alta/edición. Solo devuelve el punto confirmado por el usuario. */
public class UbicacionHotelSheet extends DialogFragment {
    public static final String TAG = "mapa_ubicacion_hotel";
    public static final String RESULTADO = "ubicacion_hotel_resultado";
    public static final String LATITUD = "latitud", LONGITUD = "longitud", DIRECCION = "direccion",
            CIUDAD = "ciudad", DISTRITO = "distrito";
    private static final String CONSULTA = "consulta", ESTADO_MAPA = "mapa_estado";
    private SheetUbicacionHotelBinding binding;
    private UbicacionHotelViewModel viewModel;
    private ResultadosAdapter resultados;
    private MapView vistaMapa;
    private GoogleMap mapa;
    private Marker marcador;
    private boolean mapaCargado;
    private LatLng ultimaCamara;
    private final Runnable cargaLenta = () -> {
        if (binding != null && !mapaCargado) avisoMapa(R.string.ubicacion_hotel_mapa_error);
    };

    public static UbicacionHotelSheet nueva(double latitud, double longitud, @Nullable String consultaInicial) {
        UbicacionHotelSheet hoja = new UbicacionHotelSheet();
        Bundle argumentos = new Bundle();
        argumentos.putDouble(LATITUD, latitud); argumentos.putDouble(LONGITUD, longitud);
        argumentos.putString(CONSULTA, consultaInicial == null ? "" : consultaInicial);
        hoja.setArguments(argumentos);
        return hoja;
    }

    @Override public void onCreate(@Nullable Bundle estado) {
        super.onCreate(estado);
        setStyle(STYLE_NORMAL, R.style.Theme_Project);
    }

    @NonNull @Override public Dialog onCreateDialog(@Nullable Bundle estado) {
        Dialog dialogo = super.onCreateDialog(estado);
        dialogo.setCanceledOnTouchOutside(false);
        return dialogo;
    }

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater inflater,
            @Nullable ViewGroup container, @Nullable Bundle estado) {
        binding = SheetUbicacionHotelBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override public void onViewCreated(@NonNull View vista, @Nullable Bundle estado) {
        super.onViewCreated(vista, estado);
        InsetUtils.applySystemBarsPadding(binding.getRoot());
        binding.ubicacionHeader.setTitulo(R.string.ubicacion_hotel_titulo);
        binding.ubicacionHeader.mostrarVolver(v -> dismiss());
        viewModel = new ViewModelProvider(this, new AbstractSavedStateViewModelFactory(this, null) {
            @NonNull @Override protected <T extends ViewModel> T create(@NonNull String key,
                    @NonNull Class<T> modelClass, @NonNull SavedStateHandle handle) {
                return modelClass.cast(new UbicacionHotelViewModel(handle, new GeocodificadorAndroid(requireContext())));
            }
        }).get(UbicacionHotelViewModel.class);
        Bundle argumentos = getArguments();
        viewModel.iniciar(argumentos == null ? Double.NaN : argumentos.getDouble(LATITUD, Double.NaN),
                argumentos == null ? Double.NaN : argumentos.getDouble(LONGITUD, Double.NaN),
                argumentos == null ? "" : argumentos.getString(CONSULTA, ""));
        binding.ubicacionConsulta.setText(viewModel.getConsulta());
        binding.ubicacionConsulta.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                viewModel.escribirConsulta(s.toString());
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        resultados = new ResultadosAdapter(lugar -> {
            ocultarTeclado();
            viewModel.seleccionarResultado(lugar);
        });
        binding.ubicacionResultados.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.ubicacionResultados.setAdapter(resultados);
        binding.ubicacionBuscar.setOnClickListener(v -> buscar());
        binding.ubicacionConsulta.setOnEditorActionListener((texto, accion, evento) -> {
            if (accion == EditorInfo.IME_ACTION_SEARCH) { buscar(); return true; }
            return false;
        });
        binding.ubicacionConfirmar.setOnClickListener(v -> confirmar());
        viewModel.getSeleccion().observe(getViewLifecycleOwner(), this::pintarSeleccion);
        viewModel.getBusqueda().observe(getViewLifecycleOwner(), this::pintarBusqueda);
        viewModel.getResolviendo().observe(getViewLifecycleOwner(), buscando -> {
            binding.ubicacionAviso.setVisibility(Boolean.TRUE.equals(buscando) ? View.VISIBLE : View.GONE);
            if (Boolean.TRUE.equals(buscando)) binding.ubicacionAviso.setText(R.string.ubicacion_hotel_resolviendo);
            actualizarConfirmacion();
        });
        viewModel.getAviso().observe(getViewLifecycleOwner(), mensaje -> {
            binding.ubicacionAviso.setVisibility(mensaje == null ? View.GONE : View.VISIBLE);
            binding.ubicacionAviso.setText(mensaje);
            actualizarConfirmacion();
        });
        crearMapa(estado);
    }

    private void buscar() {
        ocultarTeclado();
        viewModel.buscar(binding.ubicacionConsulta.getText() == null ? "" : binding.ubicacionConsulta.getText().toString());
    }

    private void crearMapa(@Nullable Bundle estado) {
        if (!claveConfigurada()) { avisoMapa(R.string.ubicacion_hotel_sin_clave); return; }
        try {
            vistaMapa = new MapView(requireContext(), new GoogleMapOptions().mapType(GoogleMap.MAP_TYPE_NORMAL)
                    .zoomControlsEnabled(true).mapToolbarEnabled(false));
            binding.ubicacionMapaContenedor.addView(vistaMapa, 0,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            vistaMapa.onCreate(estado == null ? null : estado.getBundle(ESTADO_MAPA));
            MapView creada = vistaMapa;
            vistaMapa.getMapAsync(googleMap -> {
                if (binding == null || vistaMapa != creada) return;
                mapa = googleMap;
                mapa.getUiSettings().setMyLocationButtonEnabled(false);
                mapa.getUiSettings().setMapToolbarEnabled(false);
                mapa.setOnMapLoadedCallback(() -> {
                    if (binding == null || vistaMapa != creada || mapa != googleMap) return;
                    mapaCargado = true;
                    binding.getRoot().removeCallbacks(cargaLenta);
                    binding.ubicacionMapaAviso.setVisibility(View.GONE);
                });
                mapa.setOnMapClickListener(coordenadas -> {
                    if (binding == null || vistaMapa != creada || mapa != googleMap) return;
                    ocultarTeclado();
                    viewModel.seleccionarPunto(coordenadas.latitude, coordenadas.longitude);
                });
                mapa.setOnMarkerDragListener(new GoogleMap.OnMarkerDragListener() {
                    @Override public void onMarkerDragStart(@NonNull Marker marker) { }
                    @Override public void onMarkerDrag(@NonNull Marker marker) { }
                    @Override public void onMarkerDragEnd(@NonNull Marker marker) {
                        if (binding == null || vistaMapa != creada || mapa != googleMap) return;
                        LatLng posicion = marker.getPosition();
                        viewModel.seleccionarPunto(posicion.latitude, posicion.longitude);
                    }
                });
                if (viewModel.getSeleccion().getValue() == null) {
                    // Solo encuadre inicial, nunca una ubicación seleccionada por defecto.
                    mapa.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(-12.0464, -77.0428), 10f));
                }
                pintarSeleccion(viewModel.getSeleccion().getValue());
            });
        } catch (RuntimeException fallo) {
            liberarMapa();
            avisoMapa(R.string.ubicacion_hotel_mapa_error);
        }
    }

    private void pintarSeleccion(@Nullable UbicacionHotel lugar) {
        binding.ubicacionSeleccion.setText(lugar == null ? getString(R.string.ubicacion_hotel_seleccion_pendiente) : lugar.etiqueta());
        binding.ubicacionCoordenadas.setText(lugar == null ? "" : getString(
                R.string.ubicacion_hotel_coordenadas, lugar.latitud, lugar.longitud));
        if (lugar != null && mapa != null) {
            LatLng posicion = new LatLng(lugar.latitud, lugar.longitud);
            if (marcador == null) marcador = mapa.addMarker(new MarkerOptions().position(posicion)
                    .draggable(true).title(getString(R.string.ubicacion_hotel_marcador)));
            else marcador.setPosition(posicion);
            if (!posicion.equals(ultimaCamara)) {
                ultimaCamara = posicion;
                mapa.animateCamera(CameraUpdateFactory.newLatLngZoom(posicion, Math.max(16f, mapa.getCameraPosition().zoom)));
            }
        }
        actualizarConfirmacion();
    }

    private void pintarBusqueda(@Nullable UiState<List<UbicacionHotel>> estado) {
        boolean hay = estado != null && estado.isSuccess();
        resultados.mostrar(hay ? estado.requireData() : Collections.emptyList());
        binding.ubicacionResultados.setVisibility(hay ? View.VISIBLE : View.GONE);
        binding.ubicacionEstadoBusqueda.setVisibility(estado == null ? View.GONE : View.VISIBLE);
        if (estado != null) binding.ubicacionEstadoBusqueda.setText(estado.isLoading() ? getString(R.string.ubicacion_hotel_buscando)
                : hay ? getString(R.string.ubicacion_hotel_resultados) : estado.isEmpty()
                ? getString(R.string.ubicacion_hotel_sin_resultados) : estado.getMessage());
        actualizarConfirmacion();
    }

    private void actualizarConfirmacion() { binding.ubicacionConfirmar.setEnabled(viewModel.puedeConfirmar()); }

    private void confirmar() {
        if (!viewModel.puedeConfirmar() || getParentFragmentManager().isStateSaved()) return;
        UbicacionHotel punto = viewModel.getSeleccion().getValue();
        if (punto == null) return;
        Bundle resultado = new Bundle();
        resultado.putDouble(LATITUD, punto.latitud); resultado.putDouble(LONGITUD, punto.longitud);
        resultado.putString(DIRECCION, punto.direccion); resultado.putString(CIUDAD, punto.ciudad); resultado.putString(DISTRITO, punto.distrito);
        getParentFragmentManager().setFragmentResult(RESULTADO, resultado);
        dismiss();
    }

    private boolean claveConfigurada() {
        try {
            Bundle datos = requireContext().getPackageManager().getApplicationInfo(
                    requireContext().getPackageName(), PackageManager.GET_META_DATA).metaData;
            String clave = datos == null ? null : datos.getString("com.google.android.geo.API_KEY");
            return clave != null && !clave.isBlank() && !clave.startsWith("${");
        } catch (PackageManager.NameNotFoundException fallo) { return false; }
    }

    private void avisoMapa(int texto) {
        if (binding != null) { binding.ubicacionMapaAviso.setText(texto); binding.ubicacionMapaAviso.setVisibility(View.VISIBLE); }
    }
    private void ocultarTeclado() {
        if (binding == null) return;
        InputMethodManager teclado = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (teclado != null) teclado.hideSoftInputFromWindow(binding.ubicacionConsulta.getWindowToken(), 0);
        binding.ubicacionConsulta.clearFocus();
    }

    @Override public void onStart() {
        super.onStart();
        Window ventana = requireDialog().getWindow();
        if (ventana != null) {
            ventana.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            ventana.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        }
        if (vistaMapa != null) {
            vistaMapa.onStart();
            if (!mapaCargado) binding.getRoot().postDelayed(cargaLenta, 15000);
        }
    }
    @Override public void onResume() { super.onResume(); if (vistaMapa != null) vistaMapa.onResume(); }
    @Override public void onPause() {
        if (binding != null && viewModel != null) viewModel.escribirConsulta(binding.ubicacionConsulta.getText() == null
                ? "" : binding.ubicacionConsulta.getText().toString());
        if (vistaMapa != null) vistaMapa.onPause();
        super.onPause();
    }
    @Override public void onStop() {
        if (binding != null) binding.getRoot().removeCallbacks(cargaLenta);
        if (vistaMapa != null) vistaMapa.onStop();
        super.onStop();
    }
    @Override public void onSaveInstanceState(@NonNull Bundle estado) {
        super.onSaveInstanceState(estado);
        if (vistaMapa != null) { Bundle mapaEstado = new Bundle(); vistaMapa.onSaveInstanceState(mapaEstado); estado.putBundle(ESTADO_MAPA, mapaEstado); }
    }
    @Override public void onLowMemory() { super.onLowMemory(); if (vistaMapa != null) vistaMapa.onLowMemory(); }
    private void liberarMapa() {
        if (mapa != null) {
            mapa.setOnMapClickListener(null); mapa.setOnMarkerDragListener(null); mapa.setOnMapLoadedCallback(null);
        }
        if (vistaMapa != null) {
            vistaMapa.onDestroy();
            if (vistaMapa.getParent() instanceof ViewGroup grupo) grupo.removeView(vistaMapa);
            vistaMapa = null;
        }
        mapa = null; marcador = null; ultimaCamara = null; mapaCargado = false;
    }
    @Override public void onDestroyView() {
        binding.getRoot().removeCallbacks(cargaLenta);
        binding.ubicacionResultados.setAdapter(null);
        liberarMapa();
        super.onDestroyView(); binding = null; resultados = null;
    }

    private static final class ResultadosAdapter extends RecyclerView.Adapter<ResultadosAdapter.Fila> {
        private List<UbicacionHotel> lugares = Collections.emptyList();
        private final Consumer<UbicacionHotel> alElegir;
        ResultadosAdapter(Consumer<UbicacionHotel> alElegir) { this.alElegir = alElegir; }
        void mostrar(List<UbicacionHotel> datos) { lugares = new ArrayList<>(datos); notifyDataSetChanged(); }
        @NonNull @Override public Fila onCreateViewHolder(@NonNull ViewGroup padre, int tipo) {
            return new Fila(LayoutInflater.from(padre.getContext()).inflate(android.R.layout.simple_list_item_2, padre, false));
        }
        @Override public void onBindViewHolder(@NonNull Fila fila, int indice) {
            UbicacionHotel lugar = lugares.get(indice);
            fila.titulo.setText(lugar.etiqueta());
            fila.subtitulo.setText(lugar.ciudad + (lugar.distrito.isEmpty() ? "" : " · " + lugar.distrito));
            fila.itemView.setOnClickListener(v -> {
                int posicion = fila.getBindingAdapterPosition();
                if (posicion != RecyclerView.NO_POSITION) alElegir.accept(lugares.get(posicion));
            });
        }
        @Override public int getItemCount() { return lugares.size(); }
        private static final class Fila extends RecyclerView.ViewHolder {
            final TextView titulo, subtitulo;
            Fila(View vista) { super(vista); titulo = vista.findViewById(android.R.id.text1); subtitulo = vista.findViewById(android.R.id.text2); }
        }
    }
}
