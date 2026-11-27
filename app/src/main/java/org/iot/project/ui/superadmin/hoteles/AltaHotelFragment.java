package org.iot.project.ui.superadmin.hoteles;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.iot.project.R;
import org.iot.project.core.UiState;
import org.iot.project.databinding.FragmentSuperadminAltaHotelBinding;
import org.iot.project.models.Hotel;
import org.iot.project.ui.common.ubicacion.UbicacionHotelSheet;
import org.iot.project.utils.InsetUtils;

import java.util.Locale;

/**
 * Registrar un hotel (RF-007).
 *
 * <p>El alta la pide el dueño por fuera de la aplicacion y la ejecuta el
 * superadministrador, que es quien responde por lo que entra en el catalogo. Al
 * terminar, el hotel queda <b>sin publicar y sin administrador</b>: el recorrido
 * sigue con asignarle quien lo lleve, que lo complete y que lo publique.
 *
 * <p>Se validan los campos aqui ademas de en el repositorio porque el error de
 * un formulario tiene que salir en el campo que lo causo, y porque volver del
 * repositorio con "ponle un nombre al hotel" deja al superadministrador sin
 * saber cual de los seis campos es. El repositorio lo comprueba de todas formas:
 * una pantalla se puede saltar.
 */
public class AltaHotelFragment extends Fragment {

    private FragmentSuperadminAltaHotelBinding binding;
    private AltaHotelViewModel viewModel;
    private OnBackPressedCallback bloqueoRetroceso;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflador, @Nullable ViewGroup contenedor,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSuperadminAltaHotelBinding.inflate(inflador, contenedor, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View vista, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(vista, savedInstanceState);
        InsetUtils.applyTopPadding(binding.saHeader);
        binding.saHeader.setTitulo(R.string.sa_titulo_alta_hotel);
        binding.saHeader.mostrarVolver(v -> salir());

        viewModel = new ViewModelProvider(this).get(AltaHotelViewModel.class);
        bloqueoRetroceso = new OnBackPressedCallback(viewModel.estaCargando()) {
            @Override
            public void handleOnBackPressed() {
                // Se espera el resultado para no repetir un alta que sigue en curso.
            }
        };
        requireActivity().getOnBackPressedDispatcher()
                .addCallback(getViewLifecycleOwner(), bloqueoRetroceso);
        viewModel.getAlta().observe(getViewLifecycleOwner(), this::pintar);
        viewModel.getUbicacion().observe(getViewLifecycleOwner(), this::pintarUbicacion);
        getChildFragmentManager().setFragmentResultListener(UbicacionHotelSheet.RESULTADO,
                getViewLifecycleOwner(), (clave, resultado) -> recibirUbicacion(resultado));

        binding.saAltaGuardar.setOnClickListener(v -> guardar());
        binding.saAltaMapa.setOnClickListener(v -> abrirMapa());
    }

    // ----------------------------------------------------------------- Guardar

    /**
     * Registra el hotel, si el formulario esta completo.
     *
     * <p>Se leen los seis campos antes de decidir, en vez de parar en el primero
     * que falle: estan todos a la vista y marcarlos de una vez evita el ir y
     * venir de guardar, corregir, guardar.
     *
     * <p>La direccion se pide aunque el repositorio no la exija: la direccion del
     * hotel viaja al detalle del cliente y al punto de recogida del traslado, y
     * un hotel sin ella no se puede enseñar entero. El alta es el unico momento
     * en que quien la sabe esta al telefono.
     */
    private void guardar() {
        if (viewModel.estaCargando()) {
            return;
        }
        limpiarErrores();
        binding.saAltaError.setVisibility(View.GONE);

        String nombre = texto(binding.saAltaNombreCampo, binding.saAltaNombre,
                R.string.sa_alta_nombre_obligatorio);
        String ciudad = texto(binding.saAltaCiudadCampo, binding.saAltaCiudad,
                R.string.sa_alta_ciudad_obligatoria);
        String distrito = texto(binding.saAltaDistritoCampo, binding.saAltaDistrito,
                R.string.sa_alta_distrito_obligatorio);
        String direccion = texto(binding.saAltaDireccionCampo, binding.saAltaDireccion,
                R.string.sa_alta_direccion_obligatoria);
        AltaHotelViewModel.Ubicacion punto = viewModel.getUbicacion().getValue();
        if (punto == null) {
            binding.saAltaMapaError.setText(R.string.sa_ubicacion_mapa_obligatoria);
            binding.saAltaMapaError.setVisibility(View.VISIBLE);
        }

        if (nombre == null || ciudad == null || distrito == null || direccion == null || punto == null) {
            return;
        }
        viewModel.registrar(nombre, ciudad, distrito, direccion, punto.latitud, punto.longitud);
    }

    private void limpiarErrores() {
        binding.saAltaNombreCampo.setError(null);
        binding.saAltaCiudadCampo.setError(null);
        binding.saAltaDistritoCampo.setError(null);
        binding.saAltaDireccionCampo.setError(null);
        binding.saAltaLatitudCampo.setError(null);
        binding.saAltaLongitudCampo.setError(null);
        binding.saAltaMapaError.setVisibility(View.GONE);
    }

    // ------------------------------------------------------ Lectura de campos

    /** El texto de un campo obligatorio, o {@code null} si esta vacio. */
    @Nullable
    private String texto(@NonNull TextInputLayout campo, @NonNull TextInputEditText entrada,
                         @StringRes int errorVacio) {
        CharSequence contenido = entrada.getText();
        String valor = contenido != null ? contenido.toString().trim() : "";
        if (valor.isEmpty()) {
            campo.setError(getString(errorVacio));
            return null;
        }
        return valor;
    }

    private void abrirMapa() {
        if (viewModel.estaCargando() || getChildFragmentManager().isStateSaved()
                || getChildFragmentManager().findFragmentByTag(UbicacionHotelSheet.TAG) != null) return;
        AltaHotelViewModel.Ubicacion punto = viewModel.getUbicacion().getValue();
        StringBuilder consulta = new StringBuilder();
        agregarConsulta(consulta, binding.saAltaDireccion);
        agregarConsulta(consulta, binding.saAltaDistrito);
        agregarConsulta(consulta, binding.saAltaCiudad);
        UbicacionHotelSheet.nueva(punto == null ? Double.NaN : punto.latitud,
                punto == null ? Double.NaN : punto.longitud, consulta.toString())
                .showNow(getChildFragmentManager(), UbicacionHotelSheet.TAG);
    }

    private void recibirUbicacion(@NonNull Bundle resultado) {
        if (!viewModel.elegirUbicacion(resultado.getDouble(UbicacionHotelSheet.LATITUD, Double.NaN),
                resultado.getDouble(UbicacionHotelSheet.LONGITUD, Double.NaN))) return;
        completarSiHayDato(binding.saAltaDireccion, resultado.getString(UbicacionHotelSheet.DIRECCION));
        completarSiHayDato(binding.saAltaCiudad, resultado.getString(UbicacionHotelSheet.CIUDAD));
        completarSiHayDato(binding.saAltaDistrito, resultado.getString(UbicacionHotelSheet.DISTRITO));
        limpiarErrores();
    }

    private void pintarUbicacion(@Nullable AltaHotelViewModel.Ubicacion punto) {
        binding.saAltaLatitud.setText(punto == null ? "" : String.format(Locale.ROOT, "%.7f", punto.latitud));
        binding.saAltaLongitud.setText(punto == null ? "" : String.format(Locale.ROOT, "%.7f", punto.longitud));
        if (punto != null) binding.saAltaMapaError.setVisibility(View.GONE);
    }

    private static void agregarConsulta(StringBuilder consulta, TextInputEditText campo) {
        String texto = campo.getText() == null ? "" : campo.getText().toString().trim();
        if (texto.isEmpty()) return;
        if (consulta.length() > 0) consulta.append(", ");
        consulta.append(texto);
    }

    private static void completarSiHayDato(TextInputEditText campo, @Nullable String texto) {
        // El punto manual puede no tener una dirección: conserva lo escrito para revisarlo.
        if (texto != null && !texto.trim().isEmpty()) campo.setText(texto.trim());
    }

    // ------------------------------------------------------------------ Estado

    private void pintar(@Nullable UiState<Hotel> estado) {
        boolean cargando = estado != null && estado.isLoading();
        bloqueoRetroceso.setEnabled(cargando);
        habilitarFormulario(!cargando);
        binding.saAltaGuardar.setText(cargando
                ? R.string.sa_alta_guardando_red : R.string.sa_alta_guardar);
        if (cargando) {
            binding.saAltaError.setVisibility(View.GONE);
        }
        if (estado == null) {
            return;
        }
        switch (estado.getStatus()) {
            case LOADING:
                // El guardado tarda lo que tarda el repositorio, y un segundo
                // toque registraria el hotel dos veces.
                binding.saAltaGuardar.setEnabled(false);
                break;
            case SUCCESS:
                binding.saAltaGuardar.setEnabled(false);
                volverCon(estado.requireData());
                break;
            case EMPTY:
            case ERROR:
            default:
                binding.saAltaGuardar.setEnabled(true);
                binding.saAltaError.setText(estado.getMessage() != null
                        ? estado.getMessage() : getString(R.string.estado_error_mensaje));
                binding.saAltaError.setVisibility(View.VISIBLE);
                break;
        }
    }

    /**
     * Vuelve a la lista dejando dicho que hotel se acaba de registrar.
     *
     * <p>El aviso no se da aqui: esta pantalla se va, y un aviso sobre una vista
     * que desaparece no lo lee nadie. Se deja escrito en la entrada de la lista,
     * que es quien tiene que enseñar el hotel recien creado y quien sabe como se
     * llama la cuenta que acaba de llegar.
     */
    private void volverCon(@NonNull Hotel hotel) {
        NavController controlador = Navigation.findNavController(requireView());
        NavBackStackEntry lista = controlador.getPreviousBackStackEntry();
        if (lista != null) {
            lista.getSavedStateHandle().set(
                    SuperadminHotelesFragment.CLAVE_HOTEL_REGISTRADO, hotel.getNombre());
        }
        controlador.popBackStack();
    }

    private void salir() {
        if (viewModel != null && viewModel.estaCargando()) {
            return;
        }
        Navigation.findNavController(requireView()).popBackStack();
    }

    private void habilitarFormulario(boolean habilitado) {
        binding.saAltaNombreCampo.setEnabled(habilitado);
        binding.saAltaCiudadCampo.setEnabled(habilitado);
        binding.saAltaDistritoCampo.setEnabled(habilitado);
        binding.saAltaDireccionCampo.setEnabled(habilitado);
        binding.saAltaLatitudCampo.setEnabled(habilitado);
        binding.saAltaLongitudCampo.setEnabled(habilitado);
        binding.saAltaMapa.setEnabled(habilitado);
        binding.saHeader.getBotonVolver().setEnabled(habilitado);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
        bloqueoRetroceso = null;
    }
}
