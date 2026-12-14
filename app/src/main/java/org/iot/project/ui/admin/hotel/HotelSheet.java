package org.iot.project.ui.admin.hotel;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputLayout;

import org.iot.project.R;
import org.iot.project.core.SessionManager;
import org.iot.project.core.UiState;
import org.iot.project.core.ViewModelGrafo;
import org.iot.project.databinding.SheetHotelBinding;
import org.iot.project.models.Hotel;
import org.iot.project.models.Role;
import org.iot.project.ui.common.ubicacion.UbicacionHotelSheet;

import java.util.Locale;
import java.util.Objects;

/**
 * Formulario de los datos del hotel (§42, RF-010).
 *
 * <p>Recibe lo que hay que editar por argumentos y no busca el hotel en el
 * ViewModel: los datos son cadenas y números, que sí caben en un
 * paquete, y así la hoja se puede abrir con lo que hay en pantalla sin
 * depender de que el hotel esté cargado en un sitio concreto.
 *
 * <p>Quien guarda es el ViewModel de la pantalla —esta hoja no tiene
 * repositorio propio— y el resultado llega por un canal que solo lee ella. Al
 * salir bien se cierra sin avisar: un Snackbar dentro de una hoja que se está
 * cerrando desaparece con ella, y la confirmación es la pantalla de detrás,
 * que ya se repintó con los datos nuevos.
 */
public class HotelSheet extends BottomSheetDialogFragment {

    public static final String TAG = "hotel";

    private static final String ARG_NOMBRE = "nombre";
    private static final String ARG_DESCRIPCION = "descripcion";
    private static final String ARG_DIRECCION = "direccion";
    private static final String ARG_CIUDAD = "ciudad";
    private static final String ARG_DISTRITO = "distrito";
    private static final String ARG_HOTEL_ID = "hotelId";
    private static final String ARG_USUARIO = "usuarioId";
    private static final String ARG_LATITUD = "latitud";
    private static final String ARG_LONGITUD = "longitud";
    private static final String ARG_MONTO_TAXI = "montoMinimoTaxi";

    private SheetHotelBinding binding;
    private HotelDatosViewModel viewModel;
    private double latitudElegida = Double.NaN;
    private double longitudElegida = Double.NaN;
    private String hotelFormulario;
    private String usuarioFormulario;

    /** La hoja, con los datos que hay que editar. */
    @NonNull
    public static HotelSheet para(@NonNull Hotel hotel) {
        HotelSheet hoja = new HotelSheet();
        Bundle argumentos = new Bundle();
        argumentos.putString(ARG_NOMBRE, hotel.getNombre());
        argumentos.putString(ARG_DESCRIPCION, hotel.getDescripcion());
        argumentos.putString(ARG_DIRECCION, hotel.getDireccion());
        argumentos.putString(ARG_CIUDAD, hotel.getCiudad());
        argumentos.putString(ARG_DISTRITO, hotel.getDistrito());
        argumentos.putString(ARG_HOTEL_ID, hotel.getId());
        argumentos.putString(ARG_USUARIO, SessionManager.getUsuarioId());
        argumentos.putDouble(ARG_LATITUD, hotel.getLatitud());
        argumentos.putDouble(ARG_LONGITUD, hotel.getLongitud());
        argumentos.putDouble(ARG_MONTO_TAXI, hotel.getMontoMinimoTaxi());
        hoja.setArguments(argumentos);
        return hoja;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflador, @Nullable ViewGroup contenedor,
                             @Nullable Bundle savedInstanceState) {
        binding = SheetHotelBinding.inflate(inflador, contenedor, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View vista, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(vista, savedInstanceState);

        viewModel = ViewModelGrafo.de(this, R.id.nav_hotel_admin, HotelDatosViewModel.class);

        binding.hotelCerrar.setOnClickListener(v -> {
            if (!viewModel.estaEscribiendo()) {
                viewModel.limpiarGuardado();
                dismiss();
            }
        });
        binding.hotelGuardar.setOnClickListener(v -> guardar());
        binding.hotelUbicacionMapa.setOnClickListener(v -> abrirMapa());

        rellenar(savedInstanceState);
        getChildFragmentManager().setFragmentResultListener(UbicacionHotelSheet.RESULTADO,
                getViewLifecycleOwner(), (clave, resultado) -> recibirUbicacion(resultado));

        // La hoja recreada conserva LOADING y tambien un resultado ya recibido.
        viewModel.getGuardado().observe(getViewLifecycleOwner(), this::pintar);
        viewModel.getOcupado().observe(getViewLifecycleOwner(), ocupado -> pintarEspera());
    }

    @Override
    public void onStart() {
        super.onStart();
        pintarEspera();
    }

    /** Pone en los campos lo que el hotel tiene ahora. */
    private void rellenar(@Nullable Bundle estado) {
        Bundle datos = estado != null ? estado : getArguments();
        if (datos == null) {
            return;
        }
        hotelFormulario = datos.getString(ARG_HOTEL_ID, viewModel.getHotelId());
        usuarioFormulario = datos.getString(ARG_USUARIO, SessionManager.getUsuarioId());
        binding.hotelNombre.setText(datos.getString(ARG_NOMBRE, ""));
        binding.hotelDescripcion.setText(datos.getString(ARG_DESCRIPCION, ""));
        binding.hotelDireccion.setText(datos.getString(ARG_DIRECCION, ""));
        binding.hotelCiudad.setText(datos.getString(ARG_CIUDAD, ""));
        binding.hotelDistrito.setText(datos.getString(ARG_DISTRITO, ""));
        double montoTaxi = datos.getDouble(ARG_MONTO_TAXI, 0d);
        binding.hotelMontoTaxi.setText(montoTaxi < 0 ? "" : String.valueOf(montoTaxi));
        latitudElegida = datos.getDouble(ARG_LATITUD, Double.NaN);
        longitudElegida = datos.getDouble(ARG_LONGITUD, Double.NaN);
        pintarCoordenadas();
    }

    @NonNull
    private static String numero(double valor) {
        return String.format(Locale.getDefault(), "%.6f", valor);
    }

    private void pintarCoordenadas() {
        boolean hay = coordenadasValidas(latitudElegida, longitudElegida);
        binding.hotelLatitud.setText(hay ? numero(latitudElegida) : "");
        binding.hotelLongitud.setText(hay ? numero(longitudElegida) : "");
    }

    private void abrirMapa() {
        if (!mismoHotel() || !viewModel.puedeModificar()
                || getChildFragmentManager().isStateSaved()
                || getChildFragmentManager().findFragmentByTag(UbicacionHotelSheet.TAG) != null) return;
        java.util.List<String> partes = new java.util.ArrayList<>();
        for (String parte : new String[]{texto(binding.hotelDireccion), texto(binding.hotelDistrito),
                texto(binding.hotelCiudad)}) if (!parte.isEmpty()) partes.add(parte);
        String consulta = String.join(", ", partes);
        UbicacionHotelSheet.nueva(latitudElegida, longitudElegida, consulta)
                .show(getChildFragmentManager(), UbicacionHotelSheet.TAG);
    }

    private void recibirUbicacion(@NonNull Bundle resultado) {
        if (binding == null || !mismoHotel() || viewModel.estaEscribiendo()) return;
        double latitud = resultado.getDouble(UbicacionHotelSheet.LATITUD, Double.NaN);
        double longitud = resultado.getDouble(UbicacionHotelSheet.LONGITUD, Double.NaN);
        if (!coordenadasValidas(latitud, longitud)) {
            avisar(getString(R.string.admin_ubicacion_seleccion_requerida));
            return;
        }
        latitudElegida = latitud;
        longitudElegida = longitud;
        pintarCoordenadas();
        binding.hotelLatitudCampo.setError(null);
        binding.hotelLongitudCampo.setError(null);
        completarSiExiste(binding.hotelDireccion, resultado.getString(UbicacionHotelSheet.DIRECCION));
        completarSiExiste(binding.hotelCiudad, resultado.getString(UbicacionHotelSheet.CIUDAD));
        completarSiExiste(binding.hotelDistrito, resultado.getString(UbicacionHotelSheet.DISTRITO));
    }

    private static void completarSiExiste(EditText campo, @Nullable String valor) {
        if (valor != null && !valor.trim().isEmpty()) campo.setText(valor.trim());
    }

    private boolean mismoHotel() {
        return viewModel != null && hotelFormulario != null
                && hotelFormulario.equals(viewModel.getHotelId())
                && Objects.equals(usuarioFormulario, SessionManager.getUsuarioId())
                && SessionManager.getRolActivo() == Role.ADMIN_HOTEL;
    }

    private static boolean coordenadasValidas(double latitud, double longitud) {
        return Double.isFinite(latitud) && Double.isFinite(longitud)
                && latitud >= -90d && latitud <= 90d && longitud >= -180d && longitud <= 180d
                && (latitud != 0d || longitud != 0d);
    }

    private static String texto(EditText campo) {
        return contenido(campo).trim();
    }

    private static String contenido(EditText campo) {
        return campo.getText() == null ? "" : campo.getText().toString();
    }

    // ------------------------------------------------------------------ Guardar

    /**
     * Valida y guarda.
     *
     * <p>Se leen los campos todos antes de decidir, para que los errores salgan
     * de una vez en vez de uno por intento. Lo que se comprueba aquí es lo que
     * se puede comprobar mirando el formulario: textos obligatorios y punto
     * confirmado. El repositorio valida también los datos y las coordenadas.
     */
    private void guardar() {
        if (!mismoHotel() || !viewModel.puedeModificar()) return;
        binding.hotelNombreCampo.setError(null);
        binding.hotelDireccionCampo.setError(null);
        binding.hotelCiudadCampo.setError(null);
        binding.hotelDistritoCampo.setError(null);
        binding.hotelLatitudCampo.setError(null);
        binding.hotelLongitudCampo.setError(null);
        binding.hotelMontoTaxiCampo.setError(null);

        String nombre = requerido(binding.hotelNombre, binding.hotelNombreCampo,
                R.string.admin_hotel_nombre_obligatorio);
        String direccion = requerido(binding.hotelDireccion, binding.hotelDireccionCampo,
                R.string.admin_hotel_direccion_obligatoria);
        String ciudad = requerido(binding.hotelCiudad, binding.hotelCiudadCampo,
                R.string.admin_ubicacion_ciudad_requerida);
        String distrito = requerido(binding.hotelDistrito, binding.hotelDistritoCampo,
                R.string.admin_ubicacion_distrito_requerido);
        boolean ubicada = coordenadasValidas(latitudElegida, longitudElegida);
        if (!ubicada) {
            String error = getString(R.string.admin_ubicacion_seleccion_requerida);
            binding.hotelLatitudCampo.setError(error);
            binding.hotelLongitudCampo.setError(error);
        }

        if (nombre == null || direccion == null || ciudad == null || distrito == null || !ubicada) {
            return;
        }
        double montoTaxi;
        try {
            String textoMonto = contenido(binding.hotelMontoTaxi).trim();
            montoTaxi = textoMonto.isEmpty() ? 0d : Double.parseDouble(textoMonto.replace(',', '.'));
            if (!Double.isFinite(montoTaxi) || montoTaxi < 0 || montoTaxi > 1_000_000d) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException error) {
            binding.hotelMontoTaxiCampo.setError(
                    getString(R.string.admin_hotel_monto_taxi_invalido));
            return;
        }
        CharSequence descripcion = binding.hotelDescripcion.getText();
        viewModel.guardarDatos(nombre,
                descripcion != null ? descripcion.toString().trim() : "",
                direccion, ciudad, distrito, montoTaxi, latitudElegida, longitudElegida);
    }

    /** El texto de un campo obligatorio, o {@code null} si está vacío. */
    @Nullable
    private String requerido(@NonNull EditText campo, @NonNull TextInputLayout marco,
                             int errorVacio) {
        CharSequence contenido = campo.getText();
        String valor = contenido != null ? contenido.toString().trim() : "";
        if (valor.isEmpty()) {
            marco.setError(getString(errorVacio));
            return null;
        }
        return valor;
    }

    // ------------------------------------------------------------------ Estado

    private void pintar(@Nullable UiState<Hotel> estado) {
        pintarEspera();
        if (estado == null) {
            return;
        }
        switch (estado.getStatus()) {
            case LOADING:
                break;
            case SUCCESS:
                // Sin aviso aquí: la hoja se cierra y el Snackbar se iría con
                // ella. La pantalla de detrás avisa y ya está repintada.
                dismiss();
                viewModel.limpiarGuardado();
                break;
            case EMPTY:
            case ERROR:
            default:
                avisar(estado.getMessage());
                viewModel.limpiarGuardado();
                break;
        }
    }

    private void pintarEspera() {
        if (binding == null || viewModel == null) return;
        boolean bloqueado = Boolean.TRUE.equals(viewModel.getOcupado().getValue());
        setCancelable(!bloqueado);
        binding.hotelCerrar.setEnabled(!bloqueado);
        binding.hotelGuardar.setEnabled(mismoHotel() && viewModel.puedeModificar());
        binding.hotelUbicacionMapa.setEnabled(mismoHotel() && viewModel.puedeModificar());
        binding.hotelNombreCampo.setEnabled(!bloqueado);
        binding.hotelDescripcionCampo.setEnabled(!bloqueado);
        binding.hotelDireccionCampo.setEnabled(!bloqueado);
        binding.hotelCiudadCampo.setEnabled(!bloqueado);
        binding.hotelDistritoCampo.setEnabled(!bloqueado);
        binding.hotelLatitudCampo.setEnabled(!bloqueado);
        binding.hotelLongitudCampo.setEnabled(!bloqueado);
        if (getDialog() instanceof BottomSheetDialog) {
            BottomSheetDialog dialogo = (BottomSheetDialog) getDialog();
            dialogo.setCanceledOnTouchOutside(!bloqueado);
            dialogo.getBehavior().setDraggable(!bloqueado);
        }
    }

    private void avisar(@Nullable String mensaje) {
        if (mensaje == null || mensaje.isEmpty()) {
            return;
        }
        Snackbar.make(binding.getRoot(), mensaje, Snackbar.LENGTH_LONG).show();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle estado) {
        super.onSaveInstanceState(estado);
        estado.putString(ARG_HOTEL_ID, hotelFormulario);
        estado.putString(ARG_USUARIO, usuarioFormulario);
        estado.putDouble(ARG_LATITUD, latitudElegida);
        estado.putDouble(ARG_LONGITUD, longitudElegida);
        if (binding != null) {
            estado.putString(ARG_NOMBRE, contenido(binding.hotelNombre));
            estado.putString(ARG_DESCRIPCION, contenido(binding.hotelDescripcion));
            estado.putString(ARG_DIRECCION, contenido(binding.hotelDireccion));
            estado.putString(ARG_CIUDAD, contenido(binding.hotelCiudad));
            estado.putString(ARG_DISTRITO, contenido(binding.hotelDistrito));
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
