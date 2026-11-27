package org.iot.project.ui.superadmin.conductores;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;

import com.bumptech.glide.Glide;

import org.iot.project.R;
import org.iot.project.core.UiState;
import org.iot.project.databinding.FragmentSuperadminConductorBinding;
import org.iot.project.models.Driver;
import org.iot.project.models.TaxistaAdministrado;
import org.iot.project.models.Vehicle;
import org.iot.project.utils.InsetUtils;

/** Solo el identificador viaja en la navegación; los datos se consultan en la API autenticada. */
public final class SuperadminConductorFragment extends Fragment {
    public static final String ARG_CONDUCTOR_ID = "conductorId";
    private FragmentSuperadminConductorBinding binding;
    private SuperadminConductorViewModel viewModel;

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater inflador,
            @Nullable ViewGroup contenedor, @Nullable Bundle savedInstanceState) {
        binding = FragmentSuperadminConductorBinding.inflate(inflador, contenedor, false);
        return binding.getRoot();
    }

    @Override public void onViewCreated(@NonNull View vista, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(vista, savedInstanceState);
        InsetUtils.applyTopPadding(binding.saHeader);
        binding.saHeader.setTitulo(R.string.sa_conductor_detalle_titulo);
        binding.saHeader.mostrarVolver(v -> Navigation.findNavController(v).navigateUp());
        viewModel = new ViewModelProvider(this).get(SuperadminConductorViewModel.class);
        viewModel.getContenido().observe(getViewLifecycleOwner(), this::pintar);
        binding.saConductorActualizar.setOnClickListener(v -> viewModel.reintentar());
        viewModel.abrir(getArguments() == null ? null : getArguments().getString(ARG_CONDUCTOR_ID));
    }

    @Override public void onStart() { super.onStart(); viewModel.iniciar(); }
    @Override public void onStop() { viewModel.detener(); super.onStop(); }

    private void pintar(UiState<TaxistaAdministrado> estado) {
        boolean exito = estado.isSuccess();
        binding.saConductorContenido.setVisibility(exito ? View.VISIBLE : View.GONE);
        binding.saConductorCargando.setVisibility(estado.isLoading() ? View.VISIBLE : View.GONE);
        binding.saError.setVisibility(estado.isError() ? View.VISIBLE : View.GONE);
        if (exito) llenar(estado.requireData());
        else {
            limpiarFotos();
            if (estado.isError()) binding.saError.conReintento(estado.getMessage(), v -> viewModel.reintentar());
        }
    }

    private void llenar(TaxistaAdministrado taxista) {
        Driver conductor = taxista.getPerfil();
        Vehicle auto = conductor.getVehiculo();
        binding.saConductorNombre.setText(conductor.getNombreCompleto().trim());
        binding.saConductorId.setText(getString(R.string.sa_conductor_detalle_id, taxista.getId()));
        binding.saConductorCorreo.setText(dato(conductor.getEmail()));
        binding.saConductorTelefono.setText(dato(conductor.getTelefono()));
        binding.saConductorDocumento.setText(dato(ConductorSaAdapter.concatenar(
                conductor.getTipoDocumento(), conductor.getNumeroDocumento())));
        binding.saConductorPlaca.setText(auto == null ? getString(R.string.sa_conductor_sin_vehiculo)
                : dato(auto.getPlaca()));
        binding.saConductorRating.setText(conductor.getNumServicios() > 0
                ? getString(R.string.sa_conductor_detalle_rating, conductor.getRating(), conductor.getNumServicios())
                : getString(R.string.sa_conductor_detalle_sin_rating));
        binding.saConductorEstado.setText(taxista.isHabilitado()
                ? R.string.sa_taxistas_aprobado : R.string.sa_taxistas_sin_aprobar);
        binding.saConductorCuenta.setText(taxista.isCuentaActiva()
                ? R.string.sa_taxistas_cuenta_activa : R.string.sa_taxistas_cuenta_inactiva);
        badge(binding.saConductorEstado, taxista.isHabilitado());
        badge(binding.saConductorCuenta, taxista.isCuentaActiva());
        foto(binding.saConductorFoto, conductor.getFotoUrl(), R.drawable.ic_person);
        foto(binding.saConductorVehiculoFoto, auto == null ? null : auto.getFotoUrl(), R.drawable.ic_taxi);
    }

    private String dato(String texto) {
        return texto == null || texto.isBlank() ? getString(R.string.sa_conductor_detalle_sin_dato) : texto.trim();
    }

    private void foto(ImageView vista, String url, int respaldo) {
        Glide.with(this).clear(vista);
        vista.setImageResource(respaldo);
        if (url != null && !url.isBlank()) {
            Glide.with(this).load(url).placeholder(respaldo).error(respaldo).centerCrop().into(vista);
        }
    }

    private void badge(android.widget.TextView etiqueta, boolean positivo) {
        etiqueta.setBackgroundResource(positivo ? R.drawable.bg_badge_success : R.drawable.bg_badge_warning);
        etiqueta.setTextColor(ContextCompat.getColor(requireContext(), positivo
                ? R.color.colorOnSuccessContainer : R.color.colorOnWarningContainer));
    }

    private void limpiarFotos() {
        Glide.with(this).clear(binding.saConductorFoto);
        Glide.with(this).clear(binding.saConductorVehiculoFoto);
    }

    @Override public void onDestroyView() {
        limpiarFotos();
        super.onDestroyView();
        binding = null;
    }
}
