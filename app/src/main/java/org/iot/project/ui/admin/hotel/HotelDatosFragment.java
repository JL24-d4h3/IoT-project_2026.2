package org.iot.project.ui.admin.hotel;

import android.content.res.ColorStateList;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.snackbar.Snackbar;

import org.iot.project.R;
import org.iot.project.core.UiState;
import org.iot.project.core.SessionManager;
import org.iot.project.core.ViewModelGrafo;
import org.iot.project.data.firebase.HotelFirebase;
import org.iot.project.databinding.FragmentAdminHotelDatosBinding;
import org.iot.project.databinding.ItemNearbyPlaceBinding;
import org.iot.project.models.Hotel;
import org.iot.project.models.NearbyPlace;
import org.iot.project.models.Role;
import org.iot.project.utils.AvisoDePublicacion;
import org.iot.project.utils.InsetUtils;

import java.util.List;
import java.util.Locale;
import java.util.Collections;
import java.util.Objects;

/**
 * Datos del hotel (§42, RF-010 a RF-013).
 *
 * <p>La pantalla reúne las tres cosas que el administrador puede cambiar de su
 * hotel fuera de las habitaciones y los servicios: cómo se presenta —nombre,
 * descripción, ubicación—, sus fotografías, y los lugares de interés que tiene
 * alrededor. Las tres se editan desde aquí porque las tres se leen en la misma
 * ficha del cliente, y repartirlas en tres pantallas obligaría a recordar cuál
 * de ellas tiene lo que se busca.
 *
 * <p>Las fotografías se seleccionan desde el dispositivo. Una cola conserva cada
 * solicitud mientras el servidor sube la imagen y confirma su asociación al hotel.
 */
public class HotelDatosFragment extends Fragment {

    private FragmentAdminHotelDatosBinding binding;
    private HotelDatosViewModel viewModel;
    private FotoHotelAdapter adaptadorFotos;
    private OnBackPressedCallback bloqueoRetroceso;
    private boolean selectorAbierto;
    private int limiteFotosSelector = HotelFirebase.MAX_FOTOS;
    @Nullable private String selectorUsuario;
    @Nullable private String selectorHotel;
    private final ActivityResultLauncher<PickVisualMediaRequest> seleccionarUnaFoto =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(),
                    uri -> recibirFotos(uri == null ? Collections.emptyList() : Collections.singletonList(uri)));
    private final ActivityResultLauncher<PickVisualMediaRequest> seleccionarVariasFotos =
            registerForActivityResult(new SelectorFotosHotelContract(() -> limiteFotosSelector),
                    this::recibirFotos);

    /** El hotel que hay pintado, para abrir la hoja de datos con lo que se ve. */
    @Nullable
    private Hotel hotel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflador, @Nullable ViewGroup contenedor,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentAdminHotelDatosBinding.inflate(inflador, contenedor, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View vista, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(vista, savedInstanceState);
        InsetUtils.applyTopPadding(binding.adminHotelHeader);

        binding.adminHotelHeader.setTitulo(R.string.nav_hotel_datos);
        // Vuelve aunque la barra inferior siga visible: esta pantalla no es una
        // de sus secciones, y sin flecha la única salida sería adivinar qué
        // pestaña lleva de vuelta al perfil.
        binding.adminHotelHeader.mostrarVolver(v -> {
            if (viewModel == null || !viewModel.estaEscribiendo()) {
                Navigation.findNavController(v).navigateUp();
            }
        });

        adaptadorFotos = new FotoHotelAdapter();
        adaptadorFotos.setAlQuitar(this::quitarFoto);
        binding.adminHotelFotosLista.setLayoutManager(
                new LinearLayoutManager(requireContext(), RecyclerView.HORIZONTAL, false));
        binding.adminHotelFotosLista.setAdapter(adaptadorFotos);

        binding.adminHotelEditar.setOnClickListener(v -> abrirHojaDatos());
        binding.adminHotelFotoAgregar.setOnClickListener(v -> agregarFoto());
        binding.adminHotelFotosReintentar.setOnClickListener(v -> viewModel.reintentarFotos());
        binding.adminHotelFotosDescartar.setOnClickListener(v -> viewModel.descartarFotosPendientes());
        binding.adminHotelFotosActualizar.setOnClickListener(v -> viewModel.recargar());
        binding.adminHotelLugarAgregar.setOnClickListener(v -> abrirHojaLugar());

        // El ViewModel es el del grafo y no el del fragmento: las dos hojas viven
        // en otros fragmentos y tienen que dejar el hotel cambiado aquí.
        viewModel = ViewModelGrafo.de(this, R.id.nav_hotel_admin, HotelDatosViewModel.class);
        if (savedInstanceState != null) {
            selectorAbierto = savedInstanceState.getBoolean("selectorFotosAbierto", false);
            selectorUsuario = savedInstanceState.getString("selectorFotosUsuario");
            selectorHotel = savedInstanceState.getString("selectorFotosHotel");
        }
        bloqueoRetroceso = new OnBackPressedCallback(viewModel.estaEscribiendo()) {
            @Override
            public void handleOnBackPressed() {
                // Se espera el resultado antes de abandonar una escritura.
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), bloqueoRetroceso);
        viewModel.getOcupado().observe(getViewLifecycleOwner(), ocupado -> actualizarAcciones());
        viewModel.getHotel().observe(getViewLifecycleOwner(), this::pintar);
        viewModel.getGuardado().observe(getViewLifecycleOwner(), this::pintarGuardado);
        viewModel.getFoto().observe(getViewLifecycleOwner(), this::pintarFoto);
        viewModel.getSubidaFotos().observe(getViewLifecycleOwner(), this::pintarSubidaFotos);
        viewModel.getPublicacion().observe(getViewLifecycleOwner(), this::pintarCambioDePublicacion);
        viewModel.cargar();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (viewModel != null && !selectorAbierto) viewModel.refrescarAlVolver();
    }

    // ------------------------------------------------------------------ Pinta

    private void pintar(@NonNull UiState<Hotel> estado) {
        switch (estado.getStatus()) {
            case LOADING:
                binding.adminHotelEsqueleto.setVisibility(View.VISIBLE);
                binding.adminHotelContenido.setVisibility(View.GONE);
                binding.adminHotelError.setVisibility(View.GONE);
                break;
            case SUCCESS:
                Hotel datos = estado.getData();
                if (datos == null) {
                    // Un éxito sin datos no es un éxito: se trata como error
                    // para no dejar la pantalla en blanco sin explicación.
                    pintarError(getString(R.string.estado_error_descripcion));
                    return;
                }
                binding.adminHotelEsqueleto.setVisibility(View.GONE);
                binding.adminHotelError.setVisibility(View.GONE);
                binding.adminHotelContenido.setVisibility(View.VISIBLE);
                mostrar(datos);
                break;
            case EMPTY:
            case ERROR:
            default:
                pintarError(estado.getMessage());
                break;
        }
        actualizarAcciones();
    }

    private void pintarError(@Nullable String mensaje) {
        binding.adminHotelEsqueleto.setVisibility(View.GONE);
        binding.adminHotelContenido.setVisibility(View.GONE);
        binding.adminHotelError.setVisibility(View.VISIBLE);
        binding.adminHotelError.conReintento(mensaje, v -> viewModel.recargar());
    }

    private void mostrar(@NonNull Hotel datos) {
        hotel = datos;

        binding.adminHotelNombre.setText(datos.getNombre());
        binding.adminHotelRating.setRating(datos.getRating());
        binding.adminHotelCiudad.setText(datos.getUbicacionCorta());

        binding.adminHotelFilaDireccion.bind(R.string.admin_hotel_direccion,
                datos.getDireccion(), R.string.perfil_sin_dato);
        binding.adminHotelFilaUbicacion.bind(R.string.admin_hotel_ubicacion,
                coordenadas(datos), R.string.perfil_sin_dato);

        // La descripción vacía no se deja en blanco: un hueco bajo el nombre se
        // lee como un fallo de la aplicación, y lo que pasa es que el hotel no
        // la escribió.
        binding.adminHotelDescripcion.setText(
                datos.getDescripcion() == null || datos.getDescripcion().isEmpty()
                        ? getString(R.string.admin_hotel_sin_descripcion)
                        : datos.getDescripcion());

        pintarFotos(datos);
        pintarLugares(datos.getLugaresCercanos());
        pintarPublicacion(datos);
    }

    // ----------------------------------------------------------- Publicación

    /**
     * Si el hotel se ofrece ya a los clientes, y qué le falta si no (RF-007).
     *
     * <p>El botón se enseña deshabilitado cuando el hotel todavía no está
     * completo, en vez de esconderlo: un botón que no aparece deja al
     * administrador sin saber por qué no puede publicar, y la frase de al lado es
     * justo la respuesta. Lo que hace falta para publicar lo dice el modelo
     * —fotografías y habitaciones—, no esta pantalla; aquí solo se elige cómo
     * contarlo.
     */
    private void pintarPublicacion(@NonNull Hotel datos) {
        boolean publicado = datos.isPublicado();

        binding.adminPublicacionEstado.setText(publicado
                ? R.string.sa_hotel_publicado : R.string.sa_hotel_sin_publicar);
        binding.adminPublicacionEstado.setBackgroundResource(publicado
                ? R.drawable.bg_badge_success : R.drawable.bg_badge_warning);
        binding.adminPublicacionEstado.setTextColor(color(publicado
                ? R.color.colorOnSuccessContainer : R.color.colorOnWarningContainer));
        binding.adminPublicacionTitulo.setText(publicado
                ? R.string.admin_publicacion_visible : R.string.admin_publicacion_oculto);

        if (publicado) {
            binding.adminPublicacionMotivo.setText(R.string.admin_publicacion_retirar_ayuda);
            binding.adminPublicacionAccion.setEnabled(true);
            binding.adminPublicacionAccion.setText(R.string.sa_retirar);
            binding.adminPublicacionAccion.setOnClickListener(
                    v -> viewModel.cambiarPublicacion(false));
            return;
        }

        // Lo que falta lo cuenta el mismo texto que la ficha del
        // superadministrador; cuando no falta nada, esta pantalla no se calla
        // —la frase es el sitio donde se lee que ya se puede— y lo dice.
        CharSequence falta = AvisoDePublicacion.motivo(requireContext(), datos);
        binding.adminPublicacionMotivo.setText(falta != null
                ? falta : getString(R.string.admin_publicacion_listo));
        binding.adminPublicacionAccion.setEnabled(datos.aptoParaPublicar());
        binding.adminPublicacionAccion.setText(R.string.sa_publicar);
        binding.adminPublicacionAccion.setOnClickListener(
                v -> viewModel.cambiarPublicacion(true));
    }

    /**
     * El resultado de publicar o de retirar: un aviso de una sola vez.
     *
     * <p>No hay nada que repintar aquí. La tarjeta se pinta del hotel, y el hotel
     * ya llegó cambiado por el canal de siempre; este canal solo existe para
     * decir que la operación salió bien, y por eso se limpia en cuanto se lee.
     */
    private void pintarCambioDePublicacion(@Nullable UiState<Hotel> estado) {
        actualizarAcciones();
        if (estado == null) {
            return;
        }
        switch (estado.getStatus()) {
            case LOADING:
                // El guardado tarda lo que tarda el repositorio, y un segundo
                // toque publicaría dos veces lo mismo.
                binding.adminPublicacionAccion.setEnabled(false);
                return;
            case SUCCESS:
                Hotel datos = estado.getData();
                if (datos != null) {
                    // El aviso lo decide el estado del hotel que devuelve la
                    // operacion y no lo que se pulso: publicar y retirar comparten
                    // canal, y decir "ya se ofrece" despues de retirarlo seria
                    // decir lo contrario de lo que acaba de pasar.
                    avisar(getString(datos.isPublicado()
                            ? R.string.admin_publicacion_hecha
                            : R.string.admin_retirada_hecha, datos.getNombre()));
                }
                break;
            case EMPTY:
            case ERROR:
            default:
                // Al fallar, el hotel se queda como estaba: hay que devolverle
                // el botón a su sitio, que es el que se deshabilitó al empezar.
                if (hotel != null) {
                    pintarPublicacion(hotel);
                }
                avisar(mensajeDe(estado));
                break;
        }
        viewModel.limpiarPublicacion();
    }

    @NonNull
    private ColorStateList color(@ColorRes int color) {
        return ColorStateList.valueOf(ContextCompat.getColor(requireContext(), color));
    }

    /**
     * "−12.1219, −77.0297", o {@code null} si el hotel no tiene ubicación.
     *
     * <p>Se devuelve nulo y no una cadena vacía para que {@code DataRowView}
     * ponga su propio texto de relleno: el dato que falta lo describe la fila,
     * que es quien sabe cómo se llama su hueco.
     */
    @Nullable
    private CharSequence coordenadas(@NonNull Hotel datos) {
        if (datos.getLatitud() == 0d && datos.getLongitud() == 0d) {
            return null;
        }
        return getString(R.string.admin_hotel_coordenadas,
                String.format(Locale.getDefault(), "%.4f", datos.getLatitud()),
                String.format(Locale.getDefault(), "%.4f", datos.getLongitud()));
    }

    // ------------------------------------------------------------- Fotografías

    private void pintarFotos(@NonNull Hotel datos) {
        List<String> fotos = datos.getFotos();

        // La equis se esconde cuando quitar rompería el mínimo de RF-013. El
        // repositorio lo rechazaría igualmente, pero ofrecer un botón que solo
        // puede dar error es ofrecer un error.
        adaptadorFotos.mostrar(fotos, fotos.size() > Hotel.MIN_FOTOS);

        binding.adminHotelSinFotos.setVisibility(fotos.isEmpty() ? View.VISIBLE : View.GONE);
        binding.adminHotelFotosEstado.setText(estadoFotos(datos));
    }

    /**
     * "6 fotografías · mínimo 4", o el aviso de que faltan.
     *
     * <p>Cuando no se llega al mínimo el texto dice cuántas faltan y no cuántas
     * hay: quien lee "3 fotografías · mínimo 4" tiene que restar, y quien lee
     * "falta 1" ya sabe qué hacer. En el mínimo exacto tampoco se da la cuenta:
     * lo que hace falta saber ahí es que la siguiente que se agregue es la que
     * permite quitar, y eso no lo dice un número.
     */
    @NonNull
    private CharSequence estadoFotos(@NonNull Hotel datos) {
        int cuantas = datos.getFotos().size();
        if (cuantas < Hotel.MIN_FOTOS) {
            int faltan = Hotel.MIN_FOTOS - cuantas;
            return getResources().getQuantityString(
                    R.plurals.admin_hotel_fotos_faltantes, faltan, faltan, Hotel.MIN_FOTOS);
        }
        if (cuantas == Hotel.MIN_FOTOS) {
            return getString(R.string.admin_hotel_fotos_justas);
        }
        return getString(R.string.admin_hotel_fotos_estado,
                getResources().getQuantityString(R.plurals.admin_hotel_fotos, cuantas, cuantas),
                Hotel.MIN_FOTOS);
    }

    private void agregarFoto() {
        if (!viewModel.puedeModificar() || viewModel.tieneFotosPendientes() || selectorAbierto || hotel == null) return;
        int disponibles = HotelFirebase.MAX_FOTOS - hotel.getFotos().size();
        if (disponibles <= 0) { avisar(getString(R.string.admin_fotos_limite)); return; }
        selectorUsuario = SessionManager.getUsuarioId();
        selectorHotel = viewModel.getHotelId();
        limiteFotosSelector = disponibles;
        selectorAbierto = true;
        actualizarAcciones();
        PickVisualMediaRequest.Builder peticion = new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE);
        try {
            if (disponibles == 1) seleccionarUnaFoto.launch(peticion.build());
            else seleccionarVariasFotos.launch(peticion.build());
        } catch (RuntimeException fallo) {
            selectorAbierto = false; selectorUsuario = null; selectorHotel = null;
            actualizarAcciones();
            avisar(getString(R.string.admin_fotos_selector_no_disponible));
        }
    }

    private void recibirFotos(@Nullable List<Uri> imagenes) {
        String usuario = selectorUsuario, hotelId = selectorHotel;
        selectorAbierto = false; selectorUsuario = null; selectorHotel = null;
        if (viewModel == null || binding == null || imagenes == null || imagenes.isEmpty()) {
            if (binding != null) actualizarAcciones();
            return;
        }
        if (usuario == null || hotelId == null || !Objects.equals(usuario, SessionManager.getUsuarioId())
                || !Objects.equals(hotelId, viewModel.getHotelId()) || SessionManager.getRolActivo() != Role.ADMIN_HOTEL) {
            actualizarAcciones();
            avisar(getString(R.string.admin_fotos_asignacion_cambio));
            return;
        }
        if (!viewModel.puedeModificar()) {
            actualizarAcciones();
            avisar(getString(R.string.admin_fotos_ficha_espere));
            return;
        }
        for (Uri imagen : imagenes) {
            if (imagen == null) continue;
            try { requireContext().getContentResolver().takePersistableUriPermission(imagen, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
            catch (SecurityException | IllegalArgumentException temporal) { /* El permiso temporal permite el envío actual. */ }
        }
        if (!viewModel.subirFotos(imagenes)) avisar(getString(R.string.admin_fotos_ficha_espere));
        actualizarAcciones();
    }

    private void pintarSubidaFotos(@NonNull ColaFotosHotel.Estado estado) {
        boolean pendiente = estado.pendientes();
        binding.adminHotelFotosProgreso.setVisibility(estado.enviando ? View.VISIBLE : View.GONE);
        binding.adminHotelFotosProgreso.setMax(Math.max(1, estado.total));
        binding.adminHotelFotosProgreso.setProgress(estado.confirmadas);
        binding.adminHotelFotosSubidaEstado.setVisibility(estado.total == 0 ? View.GONE : View.VISIBLE);
        if (estado.enviando) binding.adminHotelFotosSubidaEstado.setText(getString(R.string.admin_fotos_subiendo,
                estado.confirmadas + 1, estado.total, estado.confirmadas));
        else if (pendiente) binding.adminHotelFotosSubidaEstado.setText(getString(R.string.admin_fotos_pendientes,
                estado.confirmadas, estado.total, estado.error == null ? "" : estado.error));
        else if (estado.terminada()) binding.adminHotelFotosSubidaEstado.setText(getResources().getQuantityString(
                R.plurals.admin_fotos_subidas, estado.confirmadas, estado.confirmadas));
        binding.adminHotelFotosReintentar.setVisibility(pendiente && !estado.enviando ? View.VISIBLE : View.GONE);
        binding.adminHotelFotosDescartar.setVisibility(pendiente && !estado.enviando ? View.VISIBLE : View.GONE);
        binding.adminHotelFotosActualizar.setVisibility(pendiente && !estado.enviando ? View.VISIBLE : View.GONE);
        binding.adminHotelFotosReintentoAyuda.setVisibility(pendiente && !estado.enviando ? View.VISIBLE : View.GONE);
        actualizarAcciones();
    }

    private void quitarFoto(@NonNull String url) {
        if (!viewModel.puedeModificar()) return;
        viewModel.quitarFoto(url);
    }

    /**
     * El resultado de agregar o de quitar una fotografía.
     *
     * <p>El progreso de varias imágenes se mantiene separado de este aviso final.
     */
    private void pintarFoto(@Nullable UiState<Hotel> estado) {
        actualizarAcciones();
        if (estado == null) {
            return;
        }
        switch (estado.getStatus()) {
            case LOADING:
                binding.adminHotelFotoAgregar.setEnabled(false);
                // No se limpia: la operación sigue en curso y su resultado
                // todavía tiene que llegar.
                return;
            case SUCCESS:
                binding.adminHotelFotoAgregar.setEnabled(true);
                if (viewModel.fueFotoAgregada() && viewModel.cantidadFotosSubidas() > 0)
                    avisar(getResources().getQuantityString(R.plurals.admin_fotos_subidas,
                            viewModel.cantidadFotosSubidas(), viewModel.cantidadFotosSubidas()));
                else avisar(getString(viewModel.fueFotoAgregada()
                            ? R.string.admin_hotel_foto_agregada : R.string.admin_hotel_foto_quitada));
                break;
            case EMPTY:
            case ERROR:
            default:
                binding.adminHotelFotoAgregar.setEnabled(true);
                avisar(mensajeDe(estado));
                break;
        }
        viewModel.limpiarFoto();
    }

    // ----------------------------------------------------------- Lugares

    private void pintarLugares(@NonNull List<NearbyPlace> lugares) {
        binding.adminHotelLugaresLista.removeAllViews();
        binding.adminHotelSinLugares.setVisibility(lugares.isEmpty() ? View.VISIBLE : View.GONE);

        LayoutInflater inflador = LayoutInflater.from(requireContext());
        for (NearbyPlace lugar : lugares) {
            ItemNearbyPlaceBinding fila = ItemNearbyPlaceBinding.inflate(
                    inflador, binding.adminHotelLugaresLista, false);
            fila.nearbyName.setText(lugar.getNombre());
            // Mismo formato que la ficha del cliente (HotelDetailFragment): el
            // lugar se lee igual desde los dos lados porque es el mismo dato.
            fila.nearbyDistance.setText(getString(R.string.detalle_distancia,
                    lugar.getTipo(), String.format(Locale.getDefault(), "%.1f",
                            lugar.getDistanciaKm())));
            binding.adminHotelLugaresLista.addView(fila.getRoot());
        }
    }

    // ------------------------------------------------------------------ Hojas

    private void abrirHojaDatos() {
        Hotel actual = hotel;
        if (actual == null || !viewModel.puedeModificar() || getChildFragmentManager().isStateSaved()
                || getChildFragmentManager().findFragmentByTag(HotelSheet.TAG) != null) {
            // Sin hotel cargado no hay nada que editar, y en ese estado la
            // pantalla ni siquiera tiene el botón a la vista.
            return;
        }
        viewModel.limpiarGuardado();
        HotelSheet.para(actual).showNow(getChildFragmentManager(), HotelSheet.TAG);
    }

    private void abrirHojaLugar() {
        if (hotel == null || !viewModel.puedeModificar() || getChildFragmentManager().isStateSaved()
                || getChildFragmentManager().findFragmentByTag(LugarSheet.TAG) != null) {
            return;
        }
        viewModel.limpiarLugar();
        LugarSheet.nueva().showNow(getChildFragmentManager(), LugarSheet.TAG);
    }

    // ------------------------------------------------------------------ Avisos

    /** El resultado de guardar el formulario de datos (RF-010). */
    private void pintarGuardado(@Nullable UiState<Hotel> estado) {
        actualizarAcciones();
        if (estado == null) {
            return;
        }
        boolean hojaAbierta = getChildFragmentManager().findFragmentByTag(HotelSheet.TAG) != null;
        switch (estado.getStatus()) {
            case LOADING:
                return;
            case SUCCESS:
                avisar(getString(R.string.admin_hotel_guardado));
                break;
            case EMPTY:
            case ERROR:
            default:
                if (!hojaAbierta) avisar(mensajeDe(estado));
                break;
        }
        // La hoja debe recibir SUCCESS para cerrarse antes de consumirlo.
        if (!hojaAbierta) viewModel.limpiarGuardado();
    }

    private void avisar(@NonNull String mensaje) {
        Snackbar aviso = Snackbar.make(binding.getRoot(), mensaje, Snackbar.LENGTH_LONG);
        View barra = requireActivity().findViewById(R.id.bottom_nav);
        if (barra != null && barra.getVisibility() == View.VISIBLE) aviso.setAnchorView(barra);
        aviso.show();
    }

    private void actualizarAcciones() {
        if (binding == null || viewModel == null) return;
        boolean habilitado = hotel != null && viewModel.puedeModificar();
        binding.adminHotelEditar.setEnabled(habilitado);
        binding.adminHotelFotoAgregar.setEnabled(habilitado && !selectorAbierto && !viewModel.tieneFotosPendientes()
                && hotel.getFotos().size() < HotelFirebase.MAX_FOTOS);
        binding.adminHotelFotosReintentar.setEnabled(habilitado && !selectorAbierto);
        binding.adminHotelFotosDescartar.setEnabled(habilitado && !selectorAbierto);
        binding.adminHotelFotosActualizar.setEnabled(habilitado && !selectorAbierto);
        binding.adminHotelLugarAgregar.setEnabled(habilitado);
        binding.adminPublicacionAccion.setEnabled(habilitado
                && (hotel.isPublicado() || hotel.aptoParaPublicar()));
        binding.adminHotelHeader.getBotonVolver().setEnabled(!viewModel.estaEscribiendo());
        if (bloqueoRetroceso != null) bloqueoRetroceso.setEnabled(viewModel.estaEscribiendo());
        if (hotel != null && adaptadorFotos != null) {
            adaptadorFotos.mostrar(hotel.getFotos(), habilitado && hotel.getFotos().size() > Hotel.MIN_FOTOS);
            adaptadorFotos.notifyDataSetChanged();
        }
    }

    @NonNull
    private String mensajeDe(@NonNull UiState<Hotel> estado) {
        String mensaje = estado.getMessage();
        return mensaje != null && !mensaje.isEmpty()
                ? mensaje : getString(R.string.estado_error_descripcion);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putBoolean("selectorFotosAbierto", selectorAbierto);
        estado.putString("selectorFotosUsuario", selectorUsuario);
        estado.putString("selectorFotosHotel", selectorHotel);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding.adminHotelFotosLista.setAdapter(null);
        adaptadorFotos = null;
        hotel = null;
        bloqueoRetroceso = null;
        binding = null;
    }
}
