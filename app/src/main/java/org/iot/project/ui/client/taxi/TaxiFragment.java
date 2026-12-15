package org.iot.project.ui.client.taxi;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;

import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.CompositeDateValidator;
import com.google.android.material.datepicker.DateValidatorPointBackward;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import org.iot.project.R;
import org.iot.project.core.UiState;
import org.iot.project.databinding.FragmentTaxiBinding;
import org.iot.project.databinding.ItemTaxiPendienteEnvioBinding;
import org.iot.project.models.Booking;
import org.iot.project.models.Hotel;
import org.iot.project.models.TaxiService;
import org.iot.project.models.TaxiStatus;
import org.iot.project.models.ZonaAeropuerto;
import org.iot.project.ui.components.BookingSummaryView;
import org.iot.project.ui.components.TaxiRequestCardView;
import org.iot.project.utils.DateFormatter;
import org.iot.project.utils.InsetUtils;
import org.iot.project.utils.PriceFormatter;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Taxi al aeropuerto (§35 a §39). Prioridad 7 de §79.
 *
 * <p>La pantalla tiene dos caras. La primera es el estado: que servicio tiene
 * en curso, donde esta el conductor, y que traslados hizo antes. La segunda es
 * el formulario, que se abre encima y solo cuando se puede pedir algo.
 *
 * <p>El borrador conserva reserva, referencias y horario al recrear la vista.
 */
public class TaxiFragment extends Fragment {

    private static final String ESTADO_MAPA_FORMULARIO = "taxi_mapa_formulario_estado";

    private static final String TAG_FECHA = "selector_fecha_taxi";
    private static final String TAG_HORA = "selector_hora_taxi";

    /** RF-105: se valora una sola vez y el resultado se ve en el historial. */
    private static final String TAG_VALORAR = "valorar_taxi";

    /**
     * Pasado este tiempo sin reportar, la ubicacion del conductor ya no sirve
     * para decidir si conviene bajar a la calle (RC-027).
     */
    private static final long SEGUNDOS_UBICACION_FRESCA = 300L;

    /**
     * Tope de pasajeros de un traslado.
     *
     * <p>No lo impone el repositorio, lo impone el vehiculo: la flota son
     * coches y furgonetas, y un grupo mas grande necesita dos unidades. Dejar
     * el selector sin tope permitiria pedir veinte plazas y no habria coche.
     */
    private static final int MAX_PASAJEROS = 6;

    private FragmentTaxiBinding binding;
    private TaxiViewModel viewModel;

    /** Reservas pintadas en el formulario, para poder marcar la elegida. */
    private final List<BookingSummaryView> tarjetasReserva = new ArrayList<>();

    @Nullable
    private Booking reservaElegida;
    @Nullable
    private LocalDate fecha;
    @Nullable
    private LocalTime hora;

    private int pasajeros = 1;
    private boolean pintandoBorrador;
    @Nullable private String enfoquePendiente;
    private boolean argumentoEnfocado;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflador, @Nullable ViewGroup contenedor,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentTaxiBinding.inflate(inflador, contenedor, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View vista, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(vista, savedInstanceState);
        binding.taxiMapa.onCreate(savedInstanceState);
        binding.taxiMapaFormulario.onCreate(savedInstanceState == null ? null
                : savedInstanceState.getBundle(ESTADO_MAPA_FORMULARIO));
        InsetUtils.applyTopPadding(binding.header);

        binding.header.setTitulo(R.string.taxi_titulo);
        binding.header.setSubtitulo(getString(R.string.taxi_subtitulo));

        viewModel = new ViewModelProvider(this).get(TaxiViewModel.class);
        viewModel.cargar();
        enfoquePendiente = getArguments() == null ? null : getArguments().getString("taxiId");
        if (savedInstanceState != null) {
            argumentoEnfocado = savedInstanceState.getBoolean("taxiArgumentoEnfocado", argumentoEnfocado);
        }
        if (!argumentoEnfocado && enfoquePendiente != null && !enfoquePendiente.isEmpty()) {
            argumentoEnfocado = true;
            viewModel.enfocarServicio(enfoquePendiente);
            viewModel.setFormularioAbierto(false);
        } else enfoquePendiente = null;

        binding.taxiPedir.setOnClickListener(v -> abrirFormulario());
        binding.taxiIrReservas.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.bookingsFragment));
        binding.taxiQr.setOnClickListener(v -> mostrarQr());
        binding.taxiCancelarSolicitud.setOnClickListener(v -> confirmarCancelacion());
        binding.taxiVerActivo.setOnClickListener(v -> viewModel.mostrarServicioActivo());
        binding.taxiConfirmar.setOnClickListener(v -> confirmar());
        binding.taxiCancelar.setOnClickListener(v -> cerrarFormulario());
        binding.taxiFormReintentar.setOnClickListener(v -> viewModel.refrescarEnSilencio());
        binding.taxiFilaFecha.setOnClickListener(v -> elegirFecha());
        binding.taxiFilaHora.setOnClickListener(v -> elegirHora());

        binding.taxiPasajeros.configurar(R.string.taxi_pasajeros,
                getString(R.string.taxi_pasajeros_nota), 1, MAX_PASAJEROS);
        binding.taxiPasajeros.setOnValorCambiadoListener(valor -> {
            if (viewModel.isEnviando()) {
                binding.taxiPasajeros.setValor(pasajeros);
                return;
            }
            pasajeros = valor;
            guardarBorrador();
        });
        pasajeros = binding.taxiPasajeros.getValor();

        restaurarBorrador();
        binding.taxiRecogida.addTextChangedListener(observarTexto(false));
        binding.taxiDestino.addTextChangedListener(observarTexto(true));
        binding.taxiIdaVueltaSwitch.setOnCheckedChangeListener((boton, marcado) -> guardarBorrador());
        viewModel.getContenido().observe(getViewLifecycleOwner(), this::pintar);
        viewModel.getReservas().observe(getViewLifecycleOwner(), this::pintarReservas);
        viewModel.getHotelElegido().observe(getViewLifecycleOwner(), this::pintarHotel);
        viewModel.getSolicitud().observe(getViewLifecycleOwner(), this::pintarSolicitud);
        viewModel.getCancelacion().observe(getViewLifecycleOwner(), this::pintarCancelacion);
        binding.taxiFormulario.setVisibility(viewModel.isFormularioAbierto() ? View.VISIBLE : View.GONE);
    }

    @Override public void onStart() {
        super.onStart();
        if (binding != null) { binding.taxiMapa.onStart(); binding.taxiMapaFormulario.onStart(); }
        if (viewModel != null) viewModel.iniciarSeguimiento();
    }

    @Override public void onResume() {
        super.onResume();
        if (binding != null) { binding.taxiMapa.onResume(); binding.taxiMapaFormulario.onResume(); }
    }

    @Override public void onPause() {
        if (binding != null) { binding.taxiMapa.onPause(); binding.taxiMapaFormulario.onPause(); }
        super.onPause();
    }

    @Override public void onStop() {
        guardarBorrador();
        if (viewModel != null) viewModel.detenerSeguimiento();
        if (binding != null) { binding.taxiMapa.onStop(); binding.taxiMapaFormulario.onStop(); }
        super.onStop();
    }

    // ------------------------------------------------------------------
    //  Estado
    // ------------------------------------------------------------------

    private void pintar(@NonNull UiState<TaxiViewModel.Estado> estado) {
        switch (estado.getStatus()) {
            case LOADING:
                binding.taxiEsqueleto.setVisibility(View.VISIBLE);
                binding.taxiContenido.setVisibility(View.GONE);
                binding.taxiError.setVisibility(View.GONE);
                break;
            case ERROR:
                binding.taxiEsqueleto.setVisibility(View.GONE);
                binding.taxiContenido.setVisibility(View.GONE);
                binding.taxiError.setVisibility(View.VISIBLE);
                binding.taxiError.conReintento(estado.getMessage(),
                        v -> viewModel.reintentar());
                break;
            case SUCCESS:
            case EMPTY:
                binding.taxiEsqueleto.setVisibility(View.GONE);
                binding.taxiError.setVisibility(View.GONE);
                binding.taxiContenido.setVisibility(View.VISIBLE);
                TaxiViewModel.Estado datos = estado.getData();
                pintarBloques(datos != null ? datos : new TaxiViewModel.Estado(null,
                        new ArrayList<>()));
                break;
        }
    }

    private void pintarBloques(@NonNull TaxiViewModel.Estado estado) {
        boolean hayActivo = estado.tieneActivo();
        binding.taxiBloqueActivo.setVisibility(estado.tienePrincipal() ? View.VISIBLE : View.GONE);
        binding.taxiBloqueLibre.setVisibility((!hayActivo && estado.pendientesEnvio.isEmpty())
                || !reservasDisponibles().isEmpty()
                ? View.VISIBLE : View.GONE);
        pintarPendientes(estado.pendientesEnvio);

        if (estado.tienePrincipal()) {
            TaxiService principal = estado.principal;
            binding.taxiServicioTitulo.setText(principal.getEstado() == TaxiStatus.CANCELADO
                    ? R.string.taxi_cancelacion_titulo : principal.getEstado().isFinished()
                    ? R.string.taxi_flujo_finalizado_titulo : R.string.taxi_activo_titulo);
            binding.taxiVerActivo.setVisibility(hayActivo && !estado.activo.getId().equals(principal.getId())
                    ? View.VISIBLE : View.GONE);
            pintarActivo(principal);
            if (principal.getId().equals(enfoquePendiente)) {
                binding.taxiContenido.post(() -> {
                    if (binding != null) binding.taxiContenido.smoothScrollTo(0, 0);
                });
                enfoquePendiente = null;
            }
        } else {
            binding.taxiMapa.limpiarConductor();
        }
        ajustarBloqueLibre();

        pintarHistorial(estado.anteriores);
    }

    private void pintarPendientes(@NonNull List<TaxiService> pendientes) {
        binding.taxiPendientesEnvio.removeAllViews();
        binding.taxiPendientesEnvio.setVisibility(pendientes.isEmpty() ? View.GONE : View.VISIBLE);
        for (TaxiService servicio : pendientes) {
            ItemTaxiPendienteEnvioBinding tarjeta = ItemTaxiPendienteEnvioBinding.inflate(
                    LayoutInflater.from(requireContext()), binding.taxiPendientesEnvio, false);
            tarjeta.pendienteViaje.setText(getString(R.string.taxi_api_pendiente_viaje,
                    servicio.getOrigen(), servicio.getDestino(), DateFormatter.fechaCorta(servicio.getFecha()),
                    DateFormatter.hora(servicio.getHora())));
            boolean reintentable = servicio.puedeReintentarEnvioApi();
            UiState<TaxiService> solicitud = viewModel.getSolicitud().getValue();
            boolean esSolicitud = servicio.getId().equals(viewModel.getSolicitudPendienteId());
            if (esSolicitud && solicitud != null && solicitud.isError()) {
                tarjeta.pendienteEstado.setText(solicitud.getMessage());
            } else {
                tarjeta.pendienteEstado.setText(reintentable ? R.string.taxi_api_pendiente_reintentable
                        : R.string.taxi_api_pendiente_incierto);
            }
            tarjeta.pendienteReintentar.setVisibility(reintentable ? View.VISIBLE : View.GONE);
            tarjeta.pendienteReintentar.setEnabled(!viewModel.isEnviando());
            tarjeta.pendienteReintentar.setText(esSolicitud && viewModel.isEnviando()
                    ? R.string.taxi_real_guardando : R.string.taxi_api_reintentar_solicitud);
            tarjeta.pendienteReintentar.setOnClickListener(v -> viewModel.reintentarSolicitud(servicio.getId()));
            tarjeta.pendienteDescartar.setVisibility(reintentable ? View.VISIBLE : View.GONE);
            tarjeta.pendienteDescartar.setOnClickListener(v ->
                    viewModel.descartarPendiente(servicio.getId()));
            binding.taxiPendientesEnvio.addView(tarjeta.getRoot());
            if (servicio.getId().equals(enfoquePendiente)) {
                enfoquePendiente = null;
                tarjeta.getRoot().post(() -> {
                    if (binding != null) binding.taxiContenido.smoothScrollTo(0, tarjeta.getRoot().getTop());
                });
            }
        }
    }

    /**
     * El bloque sin servicio tiene dos versiones y no una.
     *
     * <p>Sin ninguna reserva no se puede pedir un traslado, asi que ofrecer el
     * boton seria llevar al cliente a un formulario que le va a decir que no.
     * Lo que hace falta ahi es explicarle de donde sale el traslado y mandarlo
     * a sus reservas.
     *
     * <p>Solo rellena el contenido del bloque; cual de los dos bloques se ve lo
     * decide {@link #pintarBloques}, que es quien sabe si hay servicio activo.
     */
    private void ajustarBloqueLibre() {
        List<Booking> disponibles = reservasDisponibles();
        boolean hayReservas = !disponibles.isEmpty();

        binding.taxiLibreTitulo.setText(hayReservas
                ? R.string.taxi_sin_pasajeros_titulo : R.string.taxi_sin_reserva_titulo);
        binding.taxiLibreMensaje.setText(hayReservas
                ? R.string.taxi_sin_pasajeros : R.string.taxi_sin_reserva);
        binding.taxiPedir.setVisibility(hayReservas ? View.VISIBLE : View.GONE);
        binding.taxiIrReservas.setVisibility(hayReservas ? View.GONE : View.VISIBLE);
        UiState<TaxiViewModel.Estado> actual = viewModel.getContenido().getValue();
        boolean hayActivo = actual != null && actual.getData() != null
                && actual.getData().tieneActivo();
        boolean hayPendientes = actual != null && actual.getData() != null
                && !actual.getData().pendientesEnvio.isEmpty();
        boolean hayDetalle = actual != null && actual.getData() != null
                && actual.getData().tienePrincipal();
        if (hayReservas && hayDetalle) {
            binding.taxiLibreTitulo.setText(R.string.taxi_flujo_otro_titulo);
            binding.taxiLibreMensaje.setText(R.string.taxi_flujo_otro_mensaje);
        }
        binding.taxiBloqueLibre.setVisibility((!hayActivo && !hayPendientes) || hayReservas ? View.VISIBLE : View.GONE);
    }

    private void pintarActivo(@NonNull TaxiService servicio) {
        binding.taxiEstado.bind(servicio);

        // RF-101: el QR solo cuando el conductor ya llego a recoger.
        binding.taxiQr.setVisibility(servicio.getApiId() != null && servicio.debeMostrarQr() ? View.VISIBLE : View.GONE);
        binding.taxiCancelarSolicitud.setVisibility(servicio.getApiId() != null
                && (servicio.getEstado() == TaxiStatus.SOLICITADO
                || servicio.getEstado() == TaxiStatus.ASIGNADO
                || servicio.getEstado() == TaxiStatus.EN_CAMINO)
                ? View.VISIBLE : View.GONE);
        binding.taxiCancelarSolicitud.setEnabled(!viewModel.isCancelando());

        pintarConductor(servicio);
        pintarMapa(servicio);
        pintarViaje(servicio);
    }

    private void pintarConductor(@NonNull TaxiService servicio) {
        boolean hay = servicio.tieneConductorAsignado();
        binding.taxiBloqueConductor.setVisibility(hay ? View.VISIBLE : View.GONE);
        if (hay) {
            binding.taxiConductor.bind(servicio.getDriver());
            binding.taxiVehiculo.bind(servicio.getDriver() != null
                    ? servicio.getDriver().getVehiculo() : null);
        }
    }

    /** El cliente sigue el reporte real durante la recogida y el traslado. */
    private void pintarMapa(@NonNull TaxiService servicio) {
        TaxiStatus estado = servicio.getEstado();
        boolean mostrar = servicio.hasRecojo() && estado != TaxiStatus.CANCELADO;
        binding.taxiTarjetaMapa.setVisibility(mostrar ? View.VISIBLE : View.GONE);
        if (!mostrar) {
            binding.taxiMapa.limpiarDestino();
            binding.taxiMapa.limpiarConductor();
            return;
        }

        binding.taxiMapa.setRecojo(servicio.getLatRecojo(), servicio.getLngRecojo());
        if (servicio.hasDestino()) {
            binding.taxiMapa.setDestino(servicio.getLatDestino(), servicio.getLngDestino());
        } else {
            binding.taxiMapa.limpiarDestino();
        }

        LocalDateTime reporte = servicio.getUltimaActualizacionUbicacion();
        if (reporte == null || !servicio.tieneConductorAsignado()) {
            // Todavia nadie reporto posicion: se enseña el punto de recojo y se
            // dice que falta, en vez de inventar un coche en el mapa.
            binding.taxiMapa.limpiarConductor();
            binding.taxiMapaDistancia.setText(estado.isFinished()
                    ? R.string.taxi_flujo_finalizado_sin_posicion : R.string.taxi_ubicacion_esperando);
            binding.taxiMapaActualizado.setVisibility(View.GONE);
            binding.taxiMapaAviso.setVisibility(View.GONE);
            return;
        }

        binding.taxiMapa.setConductor(servicio.getLatConductor(), servicio.getLngConductor());

        if (estado.isFinished()) {
            binding.taxiMapaDistancia.setText(R.string.taxi_flujo_ultima_posicion);
        } else if (estado == TaxiStatus.EN_TRASLADO) {
            // La distancia al hotel deja de indicar progreso una vez iniciado el traslado.
            binding.taxiMapaDistancia.setText(R.string.mapa_google_traslado);
        } else {
            binding.taxiMapaDistancia.setText(getString(R.string.mapa_google_distancia_recojo,
                    distanciaLegible(binding.taxiMapa.getDistanciaM())));
        }

        binding.taxiMapaActualizado.setVisibility(View.VISIBLE);
        binding.taxiMapaActualizado.setText(getString(R.string.taxi_ubicacion_actualizada,
                DateFormatter.relativo(reporte, LocalDateTime.now())));

        // RC-027: si el dato es viejo hay que decirlo, no presentarlo como si
        // fuera de ahora mismo.
        boolean vieja = servicio.ubicacionDesactualizada(LocalDateTime.now(),
                SEGUNDOS_UBICACION_FRESCA);
        binding.taxiMapaAviso.setText(estado.isFinished()
                ? R.string.taxi_flujo_mapa_finalizado : R.string.taxi_ubicacion_vieja);
        binding.taxiMapaAviso.setVisibility(estado.isFinished() || vieja ? View.VISIBLE : View.GONE);
    }

    /** Metros o kilometros, segun lo que se lea mejor: "850 m", "1,2 km". */
    @NonNull
    private String distanciaLegible(double metros) {
        if (metros < 1000d) {
            return Math.round(metros / 10d) * 10 + " m";
        }
        return String.format(Locale.getDefault(), "%.1f", metros / 1000d)
                .replace('.', ',') + " km";
    }

    private void pintarViaje(@NonNull TaxiService servicio) {
        binding.taxiFilaRecojo.bind(R.string.taxi_recogida, servicio.getOrigen(),
                R.string.perfil_sin_dato);
        binding.taxiFilaDestino.bind(R.string.taxi_destino, servicio.getDestino(),
                R.string.perfil_sin_dato);
        binding.taxiFilaCuando.bind(R.string.taxi_fecha,
                DateFormatter.fechaCorta(servicio.getFecha())
                        + " · " + DateFormatter.hora(servicio.getHora()),
                R.string.perfil_sin_dato);
        binding.taxiFilaPasajeros.bind(R.string.taxi_pasajeros,
                getResources().getQuantityString(R.plurals.taxi_pasajeros,
                        servicio.getNumPasajeros(), servicio.getNumPasajeros()),
                R.string.perfil_sin_dato);
        binding.taxiFilaPrecio.bind(R.string.taxi_precio,
                servicio.isGratuito() ? getString(R.string.taxi_gratuito)
                        : PriceFormatter.format(servicio.getPrecio()),
                R.string.perfil_sin_dato);

        binding.taxiIdaVuelta.setVisibility(servicio.isIdaYVuelta()
                ? View.VISIBLE : View.GONE);
        binding.taxiIncluido.setVisibility(servicio.isGratuito()
                ? View.VISIBLE : View.GONE);
    }

    private void pintarHistorial(@NonNull List<TaxiService> servicios) {
        binding.taxiSeccionHistorial.setVisibility(servicios.isEmpty()
                ? View.GONE : View.VISIBLE);
        binding.taxiHistorial.removeAllViews();

        LayoutInflater inflador = LayoutInflater.from(requireContext());
        for (TaxiService servicio : servicios) {
            TaxiRequestCardView tarjeta = (TaxiRequestCardView) inflador.inflate(
                    R.layout.item_taxi_historial, binding.taxiHistorial, false);
            LinearLayout.LayoutParams parametros = (LinearLayout.LayoutParams)
                    tarjeta.getLayoutParams();
            if (binding.taxiHistorial.getChildCount() > 0) {
                parametros.topMargin = getResources().getDimensionPixelSize(
                        R.dimen.space_sm);
            }
            tarjeta.bind(servicio);
            tarjeta.setOnValorar(v -> abrirValoracion(servicio.getId()));
            tarjeta.setOnAceptar(null);
            tarjeta.setOnClickListener(v -> {
                if (servicio.getApiId() != null) {
                    viewModel.enfocarServicio(servicio.getId());
                    if (binding != null) binding.taxiContenido.smoothScrollTo(0, 0);
                }
            });
            binding.taxiHistorial.addView(tarjeta);
            if (servicio.getId().equals(enfoquePendiente)) {
                enfoquePendiente = null;
                tarjeta.post(() -> {
                    if (binding != null) binding.taxiContenido.smoothScrollTo(0,
                            binding.taxiSeccionHistorial.getTop() + binding.taxiHistorial.getTop()
                                    + tarjeta.getTop());
                });
            }
        }
    }

    private void abrirValoracion(@NonNull String taxiId) {
        if (getChildFragmentManager().findFragmentByTag(TAG_VALORAR) != null) return;
        ValorarTaxiSheet.newInstance(taxiId).show(getChildFragmentManager(), TAG_VALORAR);
    }

    // ------------------------------------------------------------------
    //  Formulario
    // ------------------------------------------------------------------

    private void abrirFormulario() {
        viewModel.consumirSolicitud();
        viewModel.setFormularioAbierto(true);
        binding.taxiFormulario.setVisibility(View.VISIBLE);
        binding.taxiFormError.setVisibility(View.GONE);

        // Si solo hay una reserva posible, elegirla ya: obligar a pulsar la
        // unica opcion que existe es un paso que no decide nada.
        List<Booking> disponibles = reservasDisponibles();
        if (reservaElegida == null && disponibles.size() == 1) {
            elegirReserva(disponibles.get(0));
        }
    }

    private void cerrarFormulario() {
        if (viewModel.isEnviando()) return;
        guardarBorrador();
        viewModel.setFormularioAbierto(false);
        binding.taxiFormulario.setVisibility(View.GONE);
    }

    private void pintarReservas(@NonNull UiState<List<Booking>> estado) {
        binding.taxiReservas.removeAllViews();
        tarjetasReserva.clear();

        List<Booking> disponibles = reservasDisponibles();
        boolean hay = !disponibles.isEmpty();
        binding.taxiFormSinReserva.setVisibility(hay ? View.GONE : View.VISIBLE);
        binding.taxiFormSinReserva.setText(estado.isError() ? estado.getMessage()
                : getString(estado.isLoading() ? R.string.taxi_real_cargando_reservas
                : R.string.taxi_real_reserva_requerida));
        binding.taxiFormReintentar.setVisibility(estado.isError() ? View.VISIBLE : View.GONE);
        binding.taxiReservas.setVisibility(hay ? View.VISIBLE : View.GONE);

        LayoutInflater inflador = LayoutInflater.from(requireContext());
        for (Booking reserva : disponibles) {
            BookingSummaryView tarjeta = (BookingSummaryView) inflador.inflate(
                    R.layout.item_reserva_elegible, binding.taxiReservas, false);
            LinearLayout.LayoutParams parametros = (LinearLayout.LayoutParams)
                    tarjeta.getLayoutParams();
            if (binding.taxiReservas.getChildCount() > 0) {
                parametros.topMargin = getResources().getDimensionPixelSize(
                        R.dimen.space_sm);
            }
            tarjeta.setTag(reserva.getId());
            tarjeta.bind(reserva);
            tarjeta.setOnClickListener(v -> elegirReserva(reserva));
            binding.taxiReservas.addView(tarjeta);
            tarjetasReserva.add(tarjeta);
        }

        // Si la reserva elegida ya no esta en la lista —se cancelo desde otra
        // pantalla— la seleccion se cae con ella. Se compara por identificador
        // y no por instancia: la lista se reconstruye en cada refresco y dar por
        // hecho que trae los mismos objetos es apostar a como esta implementado
        // el repositorio.
        reservaElegida = viewModel.getReservaElegida();
        marcarReservaElegida();
        configurarPasajeros();

        // El bloque sin servicio depende de esta misma lista.
        ajustarBloqueLibre();
    }

    @NonNull
    private List<Booking> reservasDisponibles() {
        UiState<List<Booking>> estado = viewModel.getReservas().getValue();
        if (estado == null || estado.getData() == null) {
            return new ArrayList<>();
        }
        return estado.getData();
    }

    private void elegirReserva(@NonNull Booking reserva) {
        if (viewModel.isEnviando()) return;
        guardarBorrador();
        viewModel.elegirReserva(reserva);
        reservaElegida = viewModel.getReservaElegida();
        restaurarBorrador();
        marcarReservaElegida();
        configurarPasajeros();
    }

    private void marcarReservaElegida() {
        for (BookingSummaryView tarjeta : tarjetasReserva) {
            tarjeta.setElegida(tarjeta.getTag() != null
                    && tarjeta.getTag().equals(reservaElegida != null
                            ? reservaElegida.getId() : null));
        }
    }

    /**
     * La direccion de recojo la propone el hotel de la reserva.
     *
     * <p>La referencia es editable; el punto geográfico sigue siendo el hotel.
     */
    private void pintarHotel(@Nullable UiState<Hotel> estado) {
        if (estado == null) {
            binding.taxiFormPrecio.setText(R.string.taxi_real_precio_reserva);
            binding.taxiMapaFormularioCard.setVisibility(View.GONE);
            return;
        }
        switch (estado.getStatus()) {
            case SUCCESS:
                binding.taxiCampoRecogida.setError(null);
                binding.taxiFormPrecio.setText(viewModel.esGratuito()
                        ? getString(R.string.taxi_real_precio_gratis)
                        : getString(R.string.taxi_real_precio_no_incluido));
                reservaElegida = viewModel.getReservaElegida();
                restaurarBorrador();
                configurarPasajeros();
                binding.taxiConfirmar.setEnabled(viewModel.puedeSolicitar()
                        && !viewModel.isEnviando());
                // Siempre es el hotel (RT-011): aquí se confirma visualmente, no se elige.
                binding.taxiMapaFormularioCard.setVisibility(View.VISIBLE);
                binding.taxiMapaFormulario.setRecojo(estado.getData().getLatitud(),
                        estado.getData().getLongitud());
                pintarDestinoFormulario(binding.taxiDestino.getText());
                break;
            case ERROR:
                // Sin hotel no hay coordenadas, y sin coordenadas el repositorio
                // rechaza la solicitud: mejor decirlo ahora que al confirmar.
                binding.taxiCampoRecogida.setError(estado.getMessage());
                binding.taxiFormPrecio.setText(R.string.taxi_real_precio_reserva);
                binding.taxiMapaFormularioCard.setVisibility(View.GONE);
                break;
            default:
                binding.taxiFormPrecio.setText(R.string.taxi_real_precio_cargando);
                binding.taxiMapaFormularioCard.setVisibility(View.GONE);
                break;
        }
    }

    private void pintarFechaHora() {
        binding.taxiValorFecha.setText(fecha != null
                ? DateFormatter.fechaCorta(fecha) : getString(R.string.taxi_fecha));
        binding.taxiValorHora.setText(DateFormatter.hora(hora));
        binding.taxiValorFecha.setTextColor(colorDe(fecha != null));
        binding.taxiValorHora.setTextColor(colorDe(hora != null));
    }

    private int colorDe(boolean hayValor) {
        return requireContext().getColor(hayValor
                ? R.color.colorTextPrimary : R.color.colorTextSecondary);
    }

    private void elegirFecha() {
        if (viewModel.isEnviando()) return;
        if (reservaElegida != null && reservaElegida.getFechaSalida().isBefore(LocalDate.now())) {
            avisar(getString(R.string.taxi_real_reserva_requerida));
            return;
        }
        LocalDate minimo = LocalDate.now();
        if (reservaElegida != null && reservaElegida.getFechaEntrada().isAfter(minimo)) {
            minimo = reservaElegida.getFechaEntrada();
        }
        final long desde = minimo.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        final long hasta = (reservaElegida != null ? reservaElegida.getFechaSalida()
                : minimo.plusYears(1)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        CalendarConstraints restricciones = new CalendarConstraints.Builder()
                .setValidator(CompositeDateValidator.allOf(Arrays.asList(
                        DateValidatorPointForward.from(desde), DateValidatorPointBackward.before(hasta))))
                .setStart(desde)
                .setEnd(hasta)
                .build();
        MaterialDatePicker.Builder<Long> constructor = MaterialDatePicker.Builder
                .datePicker()
                .setTitleText(R.string.taxi_fecha)
                .setPositiveButtonText(R.string.accion_aplicar)
                .setNegativeButtonText(R.string.accion_cancelar)
                .setCalendarConstraints(restricciones);
        if (fecha != null && !fecha.isBefore(minimo)
                && (reservaElegida == null || !fecha.isAfter(reservaElegida.getFechaSalida()))) {
            constructor.setSelection(fecha.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli());
        }
        MaterialDatePicker<Long> selector = constructor.build();
        selector.addOnPositiveButtonClickListener(millis -> {
            if (millis != null) {
                fecha = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate();
                pintarFechaHora();
                guardarBorrador();
            }
        });
        selector.show(getChildFragmentManager(), TAG_FECHA);
    }

    private void elegirHora() {
        if (viewModel.isEnviando()) return;
        MaterialTimePicker selector = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_24H)
                .setTitleText(R.string.taxi_hora)
                .setPositiveButtonText(R.string.accion_aplicar)
                .setNegativeButtonText(R.string.accion_cancelar)
                .setHour(hora != null ? hora.getHour() : 9)
                .setMinute(hora != null ? hora.getMinute() : 0)
                .build();
        selector.addOnPositiveButtonClickListener(v -> {
            hora = LocalTime.of(selector.getHour(), selector.getMinute());
            pintarFechaHora();
            guardarBorrador();
        });
        selector.show(getChildFragmentManager(), TAG_HORA);
    }

    private void confirmar() {
        if (viewModel.isEnviando()) return;
        CharSequence recogida = binding.taxiRecogida.getText();
        CharSequence destino = binding.taxiDestino.getText();

        if (reservaElegida == null) {
            avisar(getString(R.string.taxi_falta_reserva));
            return;
        }
        if (!viewModel.puedeSolicitar()) {
            // La reserva esta elegida pero su hotel aun no llego, o fallo.
            avisar(getString(R.string.taxi_falta_ubicacion));
            return;
        }
        if (recogida == null || recogida.toString().trim().isEmpty()
                || destino == null || destino.toString().trim().isEmpty()) {
            avisar(getString(R.string.taxi_faltan_direcciones));
            return;
        }
        if (fecha == null || hora == null) {
            avisar(getString(R.string.taxi_falta_horario));
            return;
        }

        binding.taxiFormError.setVisibility(View.GONE);

        viewModel.solicitar(recogida.toString(), destino.toString(), fecha, hora,
                pasajeros, binding.taxiIdaVueltaSwitch.isChecked());
    }

    private void pintarSolicitud(@Nullable UiState<TaxiService> estado) {
        boolean cargando = estado != null && estado.isLoading();
        binding.taxiConfirmar.setEnabled(!cargando && viewModel.puedeSolicitar());
        binding.taxiCancelar.setEnabled(!cargando);
        binding.taxiRecogida.setEnabled(!cargando);
        binding.taxiDestino.setEnabled(!cargando);
        binding.taxiIdaVueltaSwitch.setEnabled(!cargando);
        binding.taxiConfirmar.setText(cargando ? R.string.taxi_real_guardando : R.string.taxi_confirmar);
        UiState<TaxiViewModel.Estado> contenido = viewModel.getContenido().getValue();
        if (contenido != null && contenido.getData() != null) pintarPendientes(contenido.getData().pendientesEnvio);
        if (estado == null) return;
        if (estado.isError()) {
            String mensaje = estado.getMessage() != null ? estado.getMessage() : "No se pudo guardar el traslado.";
            if (binding.taxiFormulario.getVisibility() == View.VISIBLE) avisar(mensaje);
            else Snackbar.make(binding.getRoot(), mensaje, Snackbar.LENGTH_LONG).show();
        }
        if (estado.isSuccess()) {
            boolean estabaAbierto = binding.taxiFormulario.getVisibility() == View.VISIBLE;
            binding.taxiFormulario.setVisibility(View.GONE);
            if (estabaAbierto || viewModel.getSolicitudPendienteId() != null) Snackbar.make(binding.getRoot(), R.string.taxi_real_solicitud_enviada,
                    Snackbar.LENGTH_LONG).show();
            viewModel.consumirSolicitud();
        }
    }

    private void avisar(@NonNull String mensaje) {
        binding.taxiFormError.setText(mensaje);
        binding.taxiFormError.setVisibility(View.VISIBLE);
    }

    private void confirmarCancelacion() {
        UiState<TaxiViewModel.Estado> estado = viewModel.getContenido().getValue();
        TaxiService principal = estado == null || estado.getData() == null ? null : estado.getData().principal;
        if (principal == null || principal.getApiId() == null
                || (principal.getEstado() != TaxiStatus.SOLICITADO
                && principal.getEstado() != TaxiStatus.ASIGNADO
                && principal.getEstado() != TaxiStatus.EN_CAMINO)
                || viewModel.isCancelando()) return;
        String taxiId = principal.getId();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.taxi_cancelacion_confirmar_titulo)
                .setMessage(R.string.taxi_cancelacion_confirmar_mensaje)
                .setNegativeButton(R.string.taxi_cancelacion_conservar, null)
                .setPositiveButton(R.string.taxi_cancelacion_accion, (dialogo, boton) -> viewModel.cancelar(taxiId))
                .show();
    }

    private void pintarCancelacion(@Nullable UiState<TaxiService> estado) {
        binding.taxiCancelarSolicitud.setEnabled(!viewModel.isCancelando());
        binding.taxiCancelarSolicitud.setText(viewModel.isCancelando()
                ? R.string.taxi_cancelacion_guardando : R.string.taxi_cancelacion_accion);
        if (estado == null || estado.isLoading()) return;
        if (estado.isSuccess()) Snackbar.make(binding.getRoot(), R.string.taxi_cancelacion_guardada,
                Snackbar.LENGTH_LONG).show();
        else if (estado.isError()) Snackbar.make(binding.getRoot(), estado.getMessage(),
                Snackbar.LENGTH_LONG).show();
        viewModel.consumirCancelacion();
    }

    private void mostrarQr() {
        if (getChildFragmentManager().findFragmentByTag(QrSheet.TAG) != null) return;
        UiState<TaxiViewModel.Estado> estado = viewModel.getContenido().getValue();
        if (estado == null || estado.getData() == null || estado.getData().principal == null) {
            return;
        }
        TaxiService mostrado = estado.getData().principal;
        if (mostrado.getApiId() == null || !mostrado.debeMostrarQr()) return;
        QrSheet.newInstance(mostrado.getId())
                .show(getChildFragmentManager(), QrSheet.TAG);
    }

    // ------------------------------------------------------------------
    //  Estado guardado
    // ------------------------------------------------------------------

    @Override
    public void onSaveInstanceState(@NonNull Bundle salida) {
        guardarBorrador();
        salida.putBoolean("taxiArgumentoEnfocado", argumentoEnfocado);
        if (binding != null) {
            binding.taxiMapa.onSaveInstanceState(salida);
            // Bundle propio: TrackingMapView siempre usa la misma clave interna, y
            // guardar los dos mapas en el bundle de la pantalla la pisaria dos veces.
            Bundle estadoFormulario = new Bundle();
            binding.taxiMapaFormulario.onSaveInstanceState(estadoFormulario);
            salida.putBundle(ESTADO_MAPA_FORMULARIO, estadoFormulario);
        }
        super.onSaveInstanceState(salida);
    }

    private void restaurarBorrador() {
        pintandoBorrador = true;
        pasajeros = viewModel.getPasajeros();
        fecha = viewModel.getFecha();
        hora = viewModel.getHora();
        binding.taxiRecogida.setText(viewModel.getOrigen());
        binding.taxiDestino.setText(viewModel.getDestino());
        String zona = viewModel.getZona();
        binding.taxiZona.setVisibility(zona.isEmpty() ? View.GONE : View.VISIBLE);
        binding.taxiZona.setText(getString(R.string.taxi_zona, zona));
        binding.taxiPasajeros.setValor(pasajeros);
        binding.taxiIdaVueltaSwitch.setChecked(viewModel.isIdaYVuelta());
        pintarFechaHora();
        pintandoBorrador = false;
    }

    private void configurarPasajeros() {
        int maximo = reservaElegida == null ? MAX_PASAJEROS
                : Math.max(1, Math.min(MAX_PASAJEROS, reservaElegida.getNumHuespedes()));
        binding.taxiPasajeros.configurar(R.string.taxi_pasajeros,
                getString(R.string.taxi_real_pasajeros_limite, maximo), 1, maximo);
        pasajeros = Math.min(pasajeros, maximo);
        binding.taxiPasajeros.setValor(pasajeros);
    }

    private void pintarDestinoFormulario(@Nullable Editable texto) {
        ZonaAeropuerto.Coordenadas punto = texto == null ? null : ZonaAeropuerto.coordenadas(texto.toString());
        if (punto != null) {
            binding.taxiMapaFormulario.setDestino(punto.latitud, punto.longitud);
            binding.taxiMapaFormularioNota.setText(R.string.taxi_mapa_formulario_nota);
        } else {
            // Un nombre editado a mano puede dejar de corresponder al aeropuerto sugerido.
            binding.taxiMapaFormulario.limpiarDestino();
            binding.taxiMapaFormularioNota.setText(R.string.taxi_mapa_formulario_sin_destino);
        }
    }

    private TextWatcher observarTexto(boolean esDestino) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable texto) {
                if (esDestino && !pintandoBorrador && binding != null) pintarDestinoFormulario(texto);
                guardarBorrador();
            }
        };
    }

    private void guardarBorrador() {
        if (pintandoBorrador || binding == null || viewModel == null || fecha == null || hora == null) return;
        viewModel.guardarFormulario(binding.taxiRecogida.getText() == null ? ""
                        : binding.taxiRecogida.getText().toString(),
                binding.taxiDestino.getText() == null ? "" : binding.taxiDestino.getText().toString(),
                fecha, hora, pasajeros, binding.taxiIdaVueltaSwitch.isChecked());
    }

    @Override
    public void onDestroyView() {
        if (binding != null) { binding.taxiMapa.onDestroy(); binding.taxiMapaFormulario.onDestroy(); }
        super.onDestroyView();
        tarjetasReserva.clear();
        binding = null;
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (binding != null) { binding.taxiMapa.onLowMemory(); binding.taxiMapaFormulario.onLowMemory(); }
    }
}
