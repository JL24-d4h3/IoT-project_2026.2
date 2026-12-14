package org.iot.project.ui.auth.registro;

import android.os.Bundle;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;

import com.google.android.material.textfield.TextInputLayout;
import com.bumptech.glide.Glide;

import org.iot.project.R;
import org.iot.project.core.PasswordPolicy;
import org.iot.project.core.UiState;
import org.iot.project.databinding.FragmentRegistroBinding;
import org.iot.project.models.Cuenta;
import org.iot.project.models.RegistroCliente;
import org.iot.project.models.Role;
import org.iot.project.models.User;
import org.iot.project.ui.auth.login.LoginFragment;
import org.iot.project.utils.InsetUtils;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Locale;

/**
 * Registro de cliente (RF-001, RF-002, §74).
 *
 * <p>La pantalla valida la confirmacion y pasa la contrasena durante la
 * solicitud de alta. Los campos de contrasena no se guardan al recrear la vista.
 */
public class RegistroFragment extends Fragment {

    /** Validacion local; Firebase y la API aplican la misma politica. */
    private static final int LARGO_MAXIMO_CONTRASENA = 128;

    private FragmentRegistroBinding binding;
    private RegistroViewModel viewModel;
    private OnBackPressedCallback bloqueoRetroceso;

    /** La cuenta que se acaba de crear, para poder devolver su correo al acceso. */
    private Cuenta cuentaCreada;
    private final ActivityResultLauncher<PickVisualMediaRequest> selectorFoto = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), this::recibirFoto);

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflador, @Nullable ViewGroup contenedor,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentRegistroBinding.inflate(inflador, contenedor, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View vista, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(vista, savedInstanceState);
        InsetUtils.applyImeAndSystemBarsPadding(binding.getRoot());
        binding.registroContrasena.setSaveEnabled(false);
        binding.registroContrasenaRepetir.setSaveEnabled(false);

        viewModel = new ViewModelProvider(this).get(RegistroViewModel.class);
        binding.registroTipoDocumento.setSimpleItems(R.array.registro_tipos_documento);
        binding.registroNacimiento.setOnClickListener(v -> elegirNacimiento());
        binding.registroNacimientoCampo.setEndIconOnClickListener(v -> elegirNacimiento());
        pintarNacimiento();
        binding.registroFotoSeleccionar.setOnClickListener(v -> seleccionarFoto());
        viewModel.getFoto().observe(getViewLifecycleOwner(), this::pintarFoto);
        bloqueoRetroceso = new OnBackPressedCallback(viewModel.estaCargando()) {
            @Override
            public void handleOnBackPressed() {
                // La solicitud debe terminar antes de abandonar el registro.
            }
        };
        requireActivity().getOnBackPressedDispatcher()
                .addCallback(getViewLifecycleOwner(), bloqueoRetroceso);
        viewModel.getAlta().observe(getViewLifecycleOwner(), this::pintar);

        binding.registroCrear.setOnClickListener(v -> enviar());
        binding.registroContrasenaRepetir.setOnEditorActionListener((campo, accion, evento) -> {
            if (accion == EditorInfo.IME_ACTION_DONE) {
                enviar();
                return true;
            }
            return false;
        });
        binding.registroIniciar.setOnClickListener(v ->
                Navigation.findNavController(v).navigateUp());
        binding.registroExitoEntrar.setOnClickListener(v -> volverAlAcceso());
    }

    // ----------------------------------------------------------------- Enviar

    private void enviar() {
        if (viewModel.estaCargando() || cuentaCreada != null) {
            return;
        }
        limpiarErrores();

        User borrador = new User("", texto(binding.registroNombres), texto(binding.registroApellidos), Role.CLIENTE);
        int tipo = Arrays.asList(getResources().getStringArray(R.array.registro_tipos_documento))
                .indexOf(texto(binding.registroTipoDocumento));
        borrador.withDocumento(tipo < 0 ? "" : RegistroCliente.TIPOS_DOCUMENTO.get(tipo),
                texto(binding.registroNumeroDocumento).toUpperCase(Locale.ROOT));
        borrador.withNacimiento(viewModel.fechaNacimiento());
        borrador.setEmail(texto(binding.registroCorreo));
        borrador.setTelefono(texto(binding.registroTelefono));
        borrador.setDireccion(texto(binding.registroDomicilio));
        try { RegistroCliente.validar(borrador); }
        catch (RegistroCliente.Validacion error) { mostrarValidacion(error); return; }
        if (viewModel.foto() == null) {
            binding.registroFotoError.setVisibility(View.VISIBLE);
            binding.registroFotoSeleccionar.requestFocus();
            return;
        }
        if (!contrasenasValidas()) {
            return;
        }

        String contrasena = binding.registroContrasena.getText().toString();
        viewModel.registrar(borrador, contrasena);
    }

    private void mostrarValidacion(RegistroCliente.Validacion error) {
        TextInputLayout campo;
        EditText entrada;
        switch (error.getCampo()) {
            case NOMBRES: campo = binding.registroNombresCampo; entrada = binding.registroNombres; break;
            case APELLIDOS: campo = binding.registroApellidosCampo; entrada = binding.registroApellidos; break;
            case TIPO_DOCUMENTO: campo = binding.registroTipoDocumentoCampo; entrada = binding.registroTipoDocumento; break;
            case NUMERO_DOCUMENTO: campo = binding.registroNumeroDocumentoCampo; entrada = binding.registroNumeroDocumento; break;
            case FECHA_NACIMIENTO: campo = binding.registroNacimientoCampo; entrada = binding.registroNacimiento; break;
            case CORREO: campo = binding.registroCorreoCampo; entrada = binding.registroCorreo; break;
            case TELEFONO: campo = binding.registroTelefonoCampo; entrada = binding.registroTelefono; break;
            default: campo = binding.registroDomicilioCampo; entrada = binding.registroDomicilio; break;
        }
        campo.setError(error.getMessage()); entrada.requestFocus();
    }

    private void elegirNacimiento() {
        if (viewModel.estaCargando() || cuentaCreada != null) return;
        LocalDate fecha = viewModel.fechaNacimiento() == null ? LocalDate.now()
                : LocalDate.parse(viewModel.fechaNacimiento());
        DatePickerDialog dialogo = new DatePickerDialog(requireContext(), (picker, ano, mes, dia) -> {
            if (binding == null || viewModel.estaCargando()) return;
            viewModel.fechaNacimiento(LocalDate.of(ano, mes + 1, dia).toString());
            binding.registroNacimientoCampo.setError(null); pintarNacimiento();
        }, fecha.getYear(), fecha.getMonthValue() - 1, fecha.getDayOfMonth());
        Calendar minimo = Calendar.getInstance(); minimo.clear(); minimo.set(1900, Calendar.JANUARY, 1);
        dialogo.getDatePicker().setMinDate(minimo.getTimeInMillis());
        dialogo.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialogo.setTitle(R.string.registro_elegir_nacimiento); dialogo.show();
    }

    private void pintarNacimiento() {
        String fecha = viewModel.fechaNacimiento();
        binding.registroNacimiento.setText(fecha == null ? "" : LocalDate.parse(fecha)
                .format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
    }

    private void seleccionarFoto() {
        if (viewModel.estaCargando() || cuentaCreada != null) return;
        try { selectorFoto.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()); }
        catch (RuntimeException fallo) { mostrarAviso(getString(R.string.registro_foto_invalida)); }
    }

    private void recibirFoto(Uri foto) {
        if (foto == null || binding == null || viewModel.estaCargando()) return;
        try { requireContext().getContentResolver().takePersistableUriPermission(foto, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (RuntimeException temporal) { /* El selector también concede acceso temporal. */ }
        if (!viewModel.seleccionarFoto(foto)) mostrarAviso(getString(R.string.registro_foto_invalida));
    }

    private void pintarFoto(String foto) {
        binding.registroFotoError.setVisibility(View.GONE);
        binding.registroFotoSeleccionar.setText(foto == null ? R.string.registro_foto_seleccionar : R.string.registro_foto_cambiar);
        Glide.with(this).load(foto == null ? null : Uri.parse(foto))
                .placeholder(R.drawable.ic_person).error(R.drawable.ic_person).circleCrop().into(binding.registroFoto);
    }

    /**
     * Comprueba las dos contrasenas antes de enviarlas al repositorio.
     *
     * <p>Se leen a variables locales que mueren al terminar el metodo: no se
     * guardan en un campo ni se registran en ningun sitio.
     */
    private boolean contrasenasValidas() {
        String contrasena = binding.registroContrasena.getText() == null
                ? "" : binding.registroContrasena.getText().toString();
        String repetida = binding.registroContrasenaRepetir.getText() == null
                ? "" : binding.registroContrasenaRepetir.getText().toString();

        if (contrasena.trim().isEmpty()) {
            marcarError(binding.registroContrasenaCampo, binding.registroContrasena,
                    R.string.acceso_error_contrasena_vacia);
            return false;
        }
        if (contrasena.length() > LARGO_MAXIMO_CONTRASENA || !PasswordPolicy.valida(contrasena)) {
            marcarError(binding.registroContrasenaCampo, binding.registroContrasena,
                    R.string.registro_error_contrasena_debil);
            return false;
        }
        if (!contrasena.equals(repetida)) {
            marcarError(binding.registroContrasenaRepetirCampo,
                    binding.registroContrasenaRepetir,
                    R.string.registro_error_contrasena_no_coincide);
            return false;
        }
        return true;
    }

    private void limpiarErrores() {
        binding.registroNombresCampo.setError(null);
        binding.registroApellidosCampo.setError(null);
        binding.registroTipoDocumentoCampo.setError(null);
        binding.registroNumeroDocumentoCampo.setError(null);
        binding.registroNacimientoCampo.setError(null);
        binding.registroCorreoCampo.setError(null);
        binding.registroTelefonoCampo.setError(null);
        binding.registroDomicilioCampo.setError(null);
        binding.registroFotoError.setVisibility(View.GONE);
        binding.registroContrasenaCampo.setError(null);
        binding.registroContrasenaRepetirCampo.setError(null);
        binding.registroAviso.setVisibility(View.GONE);
    }

    private void marcarError(@NonNull TextInputLayout campo, @NonNull EditText entrada,
                             int mensaje) {
        campo.setError(getString(mensaje));
        entrada.requestFocus();
    }

    private static String texto(@NonNull EditText campo) {
        return campo.getText() == null ? "" : campo.getText().toString().trim();
    }

    // ------------------------------------------------------------------ Pinta

    private void pintar(@Nullable UiState<Cuenta> estado) {
        bloqueoRetroceso.setEnabled(estado != null && estado.isLoading());
        if (estado == null) {
            return;
        }
        habilitarFormulario(!estado.isLoading() && !estado.isSuccess());
        binding.registroProgreso.setVisibility(estado.isLoading() ? View.VISIBLE : View.GONE);
        switch (estado.getStatus()) {
            case LOADING:
                binding.registroCrear.setEnabled(false);
                binding.registroCrear.setText(R.string.registro_creando_con_foto);
                break;
            case SUCCESS:
                limpiarContrasenas();
                binding.registroCrear.setEnabled(false);
                binding.registroCrear.setText(R.string.registro_crear);
                mostrarExito(estado.requireData());
                break;
            default:
                binding.registroCrear.setEnabled(true);
                binding.registroCrear.setText(R.string.registro_crear);
                mostrarAviso(estado.getMessage());
                break;
        }
    }

    private void mostrarExito(@NonNull Cuenta cuenta) {
        cuentaCreada = cuenta;
        binding.registroExitoMensaje.setText(
                getString(R.string.registro_listo_mensaje, cuenta.getEmail()));
        binding.registroExito.setVisibility(View.VISIBLE);
    }

    private void mostrarAviso(@Nullable String mensaje) {
        // El aviso va justo encima del boton que se acaba de pulsar, asi que
        // queda a la vista sin tener que desplazar nada.
        binding.registroAviso.setVisibility(View.VISIBLE);
        binding.registroAvisoTexto.setText(mensaje != null
                ? mensaje : getString(R.string.estado_error_mensaje));
    }

    private void habilitarFormulario(boolean habilitado) {
        binding.registroNombresCampo.setEnabled(habilitado);
        binding.registroApellidosCampo.setEnabled(habilitado);
        binding.registroTipoDocumentoCampo.setEnabled(habilitado);
        binding.registroNumeroDocumentoCampo.setEnabled(habilitado);
        binding.registroNacimientoCampo.setEnabled(habilitado);
        binding.registroCorreoCampo.setEnabled(habilitado);
        binding.registroTelefonoCampo.setEnabled(habilitado);
        binding.registroDomicilioCampo.setEnabled(habilitado);
        binding.registroFotoSeleccionar.setEnabled(habilitado);
        binding.registroContrasenaCampo.setEnabled(habilitado);
        binding.registroContrasenaRepetirCampo.setEnabled(habilitado);
        binding.registroIniciar.setEnabled(habilitado);
    }

    private void limpiarContrasenas() {
        binding.registroContrasena.setText(null);
        binding.registroContrasenaRepetir.setText(null);
    }

    // ------------------------------------------------------------- Volver

    /**
     * Vuelve al acceso dejando el correo recien creado puesto.
     *
     * <p>Se pasa por el {@code SavedStateHandle} de la entrada anterior, que es
     * el mecanismo de Navigation para devolver un dato a la pantalla que quedo
     * detras; escribir en su campo directamente obligaria a esta pantalla a
     * conocer los campos de la otra.
     */
    private void volverAlAcceso() {
        NavController controlador = Navigation.findNavController(requireView());
        NavBackStackEntry acceso = controlador.getPreviousBackStackEntry();
        if (acceso != null && cuentaCreada != null) {
            acceso.getSavedStateHandle().set(
                    LoginFragment.CLAVE_CORREO_REGISTRADO, cuentaCreada.getEmail());
        }
        viewModel.limpiarAlta();
        controlador.popBackStack();
    }

    @Override
    public void onDestroyView() {
        limpiarContrasenas();
        cuentaCreada = null;
        super.onDestroyView();
        binding = null;
        bloqueoRetroceso = null;
    }
}
