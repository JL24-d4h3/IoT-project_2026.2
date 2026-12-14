package org.iot.project.ui.components;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.content.ContextCompat;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.GoogleMapOptions;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;

import org.iot.project.R;
import org.iot.project.models.Hotel;
import org.iot.project.models.UbicacionHotel;

import java.util.Objects;

/** Muestra exclusivamente la ubicación publicada por el hotel, sin utilizar el GPS del cliente. */
public class HotelLocationMapView extends FrameLayout {
    private static final String ESTADO = "hotel_location_map";
    private static final String SDK = "sdk";
    private final AppCompatTextView aviso;
    @Nullable private MapView vistaMapa;
    @Nullable private GoogleMap mapa;
    @Nullable private Marker marcador;
    @Nullable private LatLng punto;
    @Nullable private String hotelId;
    private String nombre = "";
    private String direccion = "";
    @Nullable private Bundle estadoSdk;
    @Nullable private Bundle restauracion;
    private boolean creada;
    private boolean iniciada;
    private boolean reanudada;
    private boolean destruida;
    private boolean cargado;
    private boolean camaraPendiente = true;
    private boolean capturandoGesto;
    private int problemaMapa;

    private final Runnable comprobarCarga = () -> {
        if (!destruida && iniciada && punto != null && vistaMapa != null && !cargado) {
            problemaMapa = R.string.hotel_mapa_error_carga;
            actualizarAviso();
        }
    };

    public HotelLocationMapView(@NonNull Context contexto) { this(contexto, null); }
    public HotelLocationMapView(@NonNull Context contexto, @Nullable AttributeSet atributos) {
        this(contexto, atributos, 0);
    }
    public HotelLocationMapView(@NonNull Context contexto, @Nullable AttributeSet atributos, int estilo) {
        super(contexto, atributos, estilo);
        aviso = new AppCompatTextView(contexto);
        aviso.setGravity(Gravity.CENTER);
        aviso.setTextSize(14f);
        int margen = Math.round(16 * getResources().getDisplayMetrics().density);
        aviso.setPadding(margen, margen, margen, margen);
        aviso.setTextColor(ContextCompat.getColor(contexto, R.color.colorTextSecondary));
        aviso.setBackgroundColor(ContextCompat.getColor(contexto, R.color.colorSurface));
        addView(aviso, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        setContentDescription(contexto.getString(R.string.hotel_mapa_descripcion));
        actualizarAviso();
    }

    /** Los datos pueden llegar antes o después de onCreate; una recarga de opiniones no mueve la cámara. */
    public void mostrarHotel(@Nullable Hotel hotel) {
        if (destruida) return;
        if (hotel == null || !UbicacionHotel.coordenadasValidas(hotel.getLatitud(), hotel.getLongitud())) {
            limpiar();
            return;
        }
        LatLng siguiente = new LatLng(hotel.getLatitud(), hotel.getLongitud());
        boolean cambia = !Objects.equals(hotelId, hotel.getId()) || !siguiente.equals(punto);
        hotelId = hotel.getId();
        punto = siguiente;
        nombre = hotel.getNombre() == null ? "" : hotel.getNombre();
        direccion = hotel.getDireccion() == null ? "" : hotel.getDireccion();
        setContentDescription(getContext().getString(R.string.hotel_mapa_descripcion_hotel, nombre));
        if (cambia) camaraPendiente = !restaurarCamaraParaHotel();
        iniciarMapa();
        actualizarMarcador();
        centrar();
        actualizarAviso();
        programarComprobacion();
    }

    /** Quita el punto anterior cuando la ficha no está disponible o se cambia de hotel. */
    public void limpiar() {
        hotelId = null;
        punto = null;
        nombre = "";
        direccion = "";
        camaraPendiente = true;
        restauracion = null;
        estadoSdk = null;
        removeCallbacks(comprobarCarga);
        liberarGesto();
        actualizarMarcador();
        setContentDescription(getContext().getString(R.string.hotel_mapa_descripcion));
        actualizarAviso();
    }

    public void onCreate(@Nullable Bundle guardado) {
        if (creada || destruida) return;
        creada = true;
        restauracion = guardado == null ? null : guardado.getBundle(ESTADO);
        estadoSdk = restauracion == null ? null : restauracion.getBundle(SDK);
        if (punto != null) camaraPendiente = !restaurarCamaraParaHotel();
        iniciarMapa();
    }

    public void onStart() {
        if (destruida || iniciada) return;
        iniciada = true;
        ejecutarCiclo(() -> { if (vistaMapa != null) vistaMapa.onStart(); });
        programarComprobacion();
    }
    public void onResume() {
        if (destruida || reanudada) return;
        reanudada = true;
        ejecutarCiclo(() -> { if (vistaMapa != null) vistaMapa.onResume(); });
    }
    public void onPause() {
        if (!reanudada) return;
        reanudada = false;
        ejecutarCiclo(() -> { if (vistaMapa != null) vistaMapa.onPause(); });
    }
    public void onStop() {
        onPause();
        removeCallbacks(comprobarCarga);
        liberarGesto();
        if (!iniciada) return;
        iniciada = false;
        ejecutarCiclo(() -> { if (vistaMapa != null) vistaMapa.onStop(); });
    }
    public void onSaveInstanceState(@NonNull Bundle guardado) {
        if (destruida || vistaMapa == null) return;
        Bundle sdk = new Bundle();
        ejecutarCiclo(() -> { if (vistaMapa != null) vistaMapa.onSaveInstanceState(sdk); });
        if (vistaMapa == null) return;
        Bundle estado = new Bundle();
        estado.putBundle(SDK, sdk);
        estado.putString("hotelId", hotelId);
        if (punto != null) {
            estado.putDouble("latitud", punto.latitude);
            estado.putDouble("longitud", punto.longitude);
        }
        estado.putBoolean("camaraAplicada", !camaraPendiente && punto != null);
        guardado.putBundle(ESTADO, estado);
    }
    public void onLowMemory() {
        ejecutarCiclo(() -> { if (vistaMapa != null) vistaMapa.onLowMemory(); });
    }
    public void onDestroy() {
        if (destruida) return;
        onStop();
        destruida = true;
        removeCallbacks(comprobarCarga);
        liberarMapa();
    }

    private void iniciarMapa() {
        if (!creada || destruida || punto == null || vistaMapa != null || problemaMapa != 0) return;
        if (!tieneClaveConfigurada()) {
            problemaMapa = R.string.hotel_mapa_sin_configurar;
            actualizarAviso();
            return;
        }
        try {
            MapView nueva = new MapView(getContext(), new GoogleMapOptions()
                    .mapType(GoogleMap.MAP_TYPE_NORMAL).mapToolbarEnabled(false).zoomControlsEnabled(true));
            vistaMapa = nueva;
            addView(nueva, 0, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            nueva.onCreate(estadoSdk);
            estadoSdk = null;
            if (iniciada) nueva.onStart();
            if (reanudada) nueva.onResume();
            nueva.getMapAsync(googleMap -> {
                if (destruida || vistaMapa != nueva) return;
                try {
                    mapa = googleMap;
                    MapaEstilo.aplicar(googleMap, getContext());
                    googleMap.getUiSettings().setMyLocationButtonEnabled(false);
                    googleMap.getUiSettings().setMapToolbarEnabled(false);
                    googleMap.setOnMapLoadedCallback(() -> {
                        if (destruida || vistaMapa != nueva) return;
                        cargado = true;
                        problemaMapa = 0;
                        removeCallbacks(comprobarCarga);
                        actualizarAviso();
                    });
                    actualizarMarcador();
                    centrar();
                } catch (RuntimeException fallo) { fallarMapa(); }
            });
            programarComprobacion();
        } catch (RuntimeException fallo) { fallarMapa(); }
    }

    private boolean restaurarCamaraParaHotel() {
        if (restauracion == null) return false;
        boolean coincide = punto != null && estadoSdk != null
                && restauracion.getBoolean("camaraAplicada")
                && Objects.equals(hotelId, restauracion.getString("hotelId"))
                && Double.compare(punto.latitude, restauracion.getDouble("latitud")) == 0
                && Double.compare(punto.longitude, restauracion.getDouble("longitud")) == 0;
        restauracion = null;
        if (!coincide) estadoSdk = null;
        return coincide;
    }
    private void actualizarMarcador() {
        if (mapa == null || destruida) return;
        try {
            if (punto == null) {
                if (marcador != null) marcador.remove();
                marcador = null;
            } else if (marcador == null) {
                marcador = mapa.addMarker(new MarkerOptions().position(punto).title(nombre).snippet(direccion));
            } else {
                marcador.setPosition(punto);
                marcador.setTitle(nombre);
                marcador.setSnippet(direccion);
            }
        } catch (RuntimeException fallo) { fallarMapa(); }
    }
    private void centrar() {
        if (mapa == null || punto == null || !camaraPendiente || destruida) return;
        try {
            mapa.moveCamera(CameraUpdateFactory.newLatLngZoom(punto, 16f));
            camaraPendiente = false;
        } catch (RuntimeException fallo) { fallarMapa(); }
    }
    private void programarComprobacion() {
        removeCallbacks(comprobarCarga);
        if (iniciada && vistaMapa != null && punto != null && !cargado && problemaMapa == 0)
            postDelayed(comprobarCarga, 15_000L);
    }
    private void actualizarAviso() {
        if (punto == null) aviso.setText(R.string.hotel_mapa_sin_ubicacion);
        else if (problemaMapa != 0) aviso.setText(problemaMapa);
        else if (!cargado) aviso.setText(R.string.hotel_mapa_cargando);
        aviso.setVisibility(punto != null && cargado && problemaMapa == 0 ? View.GONE : View.VISIBLE);
    }
    /** Protected permite verificar el fallback en builds de prueba sin inicializar el SDK. */
    protected boolean tieneClaveConfigurada() {
        try {
            ApplicationInfo info = getContext().getPackageManager().getApplicationInfo(
                    getContext().getPackageName(), PackageManager.GET_META_DATA);
            String clave = info.metaData == null ? null : info.metaData.getString("com.google.android.geo.API_KEY");
            return clave != null && !clave.trim().isEmpty() && !clave.contains("${") && !clave.contains("REEMPLAZA");
        } catch (PackageManager.NameNotFoundException | RuntimeException fallo) { return false; }
    }
    private void ejecutarCiclo(Runnable accion) {
        if (destruida) return;
        try { accion.run(); } catch (RuntimeException fallo) { fallarMapa(); }
    }
    private void fallarMapa() {
        liberarMapa();
        problemaMapa = R.string.hotel_mapa_no_disponible;
        actualizarAviso();
    }
    private void liberarMapa() {
        removeCallbacks(comprobarCarga);
        liberarGesto();
        mapa = null;
        marcador = null;
        cargado = false;
        MapView anterior = vistaMapa;
        vistaMapa = null;
        if (anterior != null) {
            try { anterior.onDestroy(); } catch (RuntimeException ignorado) { }
            removeView(anterior);
        }
    }
    @Override public boolean dispatchTouchEvent(MotionEvent evento) {
        int accion = evento.getActionMasked();
        if (accion == MotionEvent.ACTION_DOWN)
            capturandoGesto = mapa != null && aviso.getVisibility() == View.GONE;
        if (capturandoGesto && getParent() != null)
            getParent().requestDisallowInterceptTouchEvent(accion != MotionEvent.ACTION_UP && accion != MotionEvent.ACTION_CANCEL);
        if (accion == MotionEvent.ACTION_UP || accion == MotionEvent.ACTION_CANCEL) capturandoGesto = false;
        return super.dispatchTouchEvent(evento);
    }
    private void liberarGesto() {
        if (capturandoGesto && getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
        capturandoGesto = false;
    }
}
