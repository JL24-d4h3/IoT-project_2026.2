package org.iot.project.ui.superadmin.administradores;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import org.iot.project.R;
import org.iot.project.core.UiState;
import org.iot.project.databinding.FragmentSuperadminAltaAdministradorBinding;
import org.iot.project.models.User;
import org.iot.project.ui.superadmin.home.SuperadminHomeFragment;
import org.iot.project.utils.InsetUtils;

public final class AltaAdministradorFragment extends Fragment {
    private FragmentSuperadminAltaAdministradorBinding binding;
    private AltaAdministradorViewModel viewModel;
    private OnBackPressedCallback bloqueo;

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater inflater,
            @Nullable ViewGroup container, @Nullable Bundle estado) {
        binding = FragmentSuperadminAltaAdministradorBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle estado) {
        InsetUtils.applyTopPadding(binding.saAdminHeader);
        binding.saAdminHeader.setTitulo(R.string.sa_admin_alta_titulo);
        binding.saAdminHeader.mostrarVolver(v -> {
            if (!viewModel.estaEnviando()) Navigation.findNavController(requireView()).popBackStack();
        });
        viewModel = new ViewModelProvider(this).get(AltaAdministradorViewModel.class);
        bloqueo = new OnBackPressedCallback(viewModel.estaEnviando()) {
            @Override public void handleOnBackPressed() { /* Esperar el resultado evita duplicados. */ }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), bloqueo);
        binding.saAdminGuardar.setOnClickListener(v -> viewModel.registrar(
                texto(binding.saAdminNombres), texto(binding.saAdminApellidos), texto(binding.saAdminEmail),
                texto(binding.saAdminTelefono), texto(binding.saAdminContrasena), texto(binding.saAdminConfirmacion)));
        viewModel.getResultado().observe(getViewLifecycleOwner(), this::pintar);
    }

    private void pintar(@Nullable UiState<User> estado) {
        boolean cargando = estado != null && estado.isLoading();
        bloqueo.setEnabled(cargando);
        binding.saAdminProgreso.setVisibility(cargando ? View.VISIBLE : View.GONE);
        binding.saAdminGuardar.setEnabled(!cargando);
        binding.saAdminGuardar.setText(cargando ? R.string.sa_admin_alta_guardando : R.string.sa_admin_alta_guardar);
        binding.saAdminHeader.getBotonVolver().setEnabled(!cargando);
        binding.saAdminNombresCampo.setEnabled(!cargando);
        binding.saAdminApellidosCampo.setEnabled(!cargando);
        binding.saAdminEmailCampo.setEnabled(!cargando);
        binding.saAdminTelefonoCampo.setEnabled(!cargando);
        binding.saAdminContrasenaCampo.setEnabled(!cargando);
        binding.saAdminConfirmacionCampo.setEnabled(!cargando);
        binding.saAdminError.setVisibility(estado != null && estado.isError() ? View.VISIBLE : View.GONE);
        if (estado != null && estado.isError()) binding.saAdminError.setText(estado.getMessage());
        if (estado != null && estado.isSuccess()) {
            binding.saAdminContrasena.setText("");
            binding.saAdminConfirmacion.setText("");
            NavController nav = Navigation.findNavController(requireView());
            NavBackStackEntry anterior = nav.getPreviousBackStackEntry();
            if (anterior != null) anterior.getSavedStateHandle().set(
                    SuperadminHomeFragment.CLAVE_ADMINISTRADOR_REGISTRADO, estado.requireData().getNombreCompleto());
            nav.popBackStack();
        }
    }

    private static String texto(EditText campo) { return campo.getText() == null ? "" : campo.getText().toString(); }
    @Override public void onDestroyView() { super.onDestroyView(); binding = null; bloqueo = null; }
}
