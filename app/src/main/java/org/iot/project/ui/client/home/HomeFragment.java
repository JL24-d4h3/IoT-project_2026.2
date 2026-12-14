package org.iot.project.ui.client.home;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.WindowCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import org.iot.project.R;
import org.iot.project.core.UiState;
import org.iot.project.core.AvisosClienteViewModel;
import org.iot.project.core.FavoritosViewModel;
import org.iot.project.databinding.FragmentHomeBinding;
import org.iot.project.models.Hotel;
import org.iot.project.models.User;
import org.iot.project.ui.common.HotelAdapter;
import org.iot.project.ui.components.LoadingSkeletonView;
import org.iot.project.utils.InsetUtils;

import java.util.List;
import java.util.Set;

/**
 * Pantalla de inicio del cliente.
 *
 * <p>No decide nada por su cuenta: observa el {@link HomeViewModel} y dibuja el
 * estado que reciba. Los cuatro estados de §50 —carga, contenido, vacío y
 * error— están contemplados, y el de error trae su botón de reintento.
 */
public class HomeFragment extends Fragment {

    private FragmentHomeBinding binding;
    private HomeViewModel viewModel;
    private HotelAdapter adaptador;
    private FavoritosViewModel favoritosViewModel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(HomeViewModel.class);

        // La barra de estado se pinta del color de la cabecera: sin esto, el
        // contenido quedaría por debajo del reloj y los iconos del sistema.
        InsetUtils.applyTopPadding(binding.header);

        configurarLista();
        configurarNavegacion();
        observar();

        // La carga se inicia una sola vez en onResume para revalidar el catalogo.
    }

    @Override
    public void onResume() {
        super.onResume();
        // Papel de día, superficie profunda de noche: los iconos acompañan.
        boolean noche = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        if (getActivity() != null && getView() != null) {
            WindowCompat.getInsetsController(getActivity().getWindow(), getView())
                    .setAppearanceLightStatusBars(!noche);
        }
        viewModel.cargar();
        favoritosViewModel.iniciar();
    }

    @Override
    public void onPause() {
        viewModel.suspender();
        favoritosViewModel.detener();
        super.onPause();
    }

    private void configurarLista() {
        adaptador = new HotelAdapter(this::abrirHotel);
        // La portada recomienda, no compara: sin la fila de servicios la
        // tarjeta se lee como una pieza editorial y no como una ficha técnica.
        adaptador.setMostrarServicios(false);
        adaptador.setOnFavoriteClickListener((hotel, esFavorito) ->
                favoritosViewModel.alternar(hotel.getId()));
        binding.listHotels.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.listHotels.setAdapter(adaptador);
        binding.listHotels.setHasFixedSize(true);
    }

    private void configurarNavegacion() {
        // Inicio no busca: manda a la pantalla de búsqueda, que es la que
        // tiene los filtros y las fechas.
        binding.searchField.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.searchFragment));
        binding.homeVerTodos.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.searchFragment));

        binding.actionNotifications.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.notificationsFragment));

        binding.swipeRefresh.setOnRefreshListener(() -> viewModel.cargar());
    }

    private void abrirHotel(@NonNull Hotel hotel) {
        Bundle args = new Bundle();
        args.putString("hotelId", hotel.getId());
        Navigation.findNavController(requireView())
                .navigate(R.id.hotelDetailFragment, args);
    }

    private void observar() {
        viewModel.getRecomendados().observe(getViewLifecycleOwner(), this::pintar);
        viewModel.getUsuario().observe(getViewLifecycleOwner(), this::pintarSaludo);
        new ViewModelProvider(requireActivity()).get(AvisosClienteViewModel.class)
                .getSinLeer().observe(getViewLifecycleOwner(), this::pintarAvisos);
        favoritosViewModel = new ViewModelProvider(requireActivity()).get(FavoritosViewModel.class);
        favoritosViewModel.getFavoritos().observe(getViewLifecycleOwner(), this::pintarFavoritos);
    }

    private void pintarFavoritos(@NonNull Set<String> favoritos) {
        adaptador.setFavoritos(favoritos);
    }

    private void pintarAvisos(@Nullable Integer cantidad) {
        boolean hay = cantidad != null && cantidad > 0;
        binding.notificationsCount.setVisibility(hay ? View.VISIBLE : View.GONE);
        if (hay) {
            binding.notificationsCount.setText(cantidad > 99
                    ? getString(R.string.avisos_contador_muchos) : String.valueOf(cantidad));
            binding.actionNotifications.setContentDescription(getResources().getQuantityString(
                    R.plurals.avisos_sin_leer, cantidad, cantidad));
        } else {
            binding.actionNotifications.setContentDescription(getString(R.string.cd_notificaciones));
        }
    }

    private void pintarSaludo(@Nullable User usuario) {
        if (usuario == null) {
            binding.greeting.setText(R.string.inicio_saludo_generico);
            return;
        }
        // Solo el nombre de pila: el saludo es un aparte, no una ficha.
        binding.greeting.setText(getString(R.string.inicio_saludo, usuario.getNombres()));
    }

    private void pintar(@NonNull UiState<List<Hotel>> estado) {
        binding.swipeRefresh.setRefreshing(false);

        // Se ocultan los cuatro y se enciende el que toca. Así no queda un
        // estado anterior visible detrás del nuevo.
        binding.skeletonContainer.setVisibility(View.GONE);
        binding.listHotels.setVisibility(View.GONE);
        binding.stateEmpty.setVisibility(View.GONE);
        binding.stateError.setVisibility(View.GONE);

        switch (estado.getStatus()) {
            case LOADING:
                mostrarEsqueleto();
                break;
            case SUCCESS:
                binding.listHotels.setVisibility(View.VISIBLE);
                adaptador.submitList(estado.getData());
                break;
            case EMPTY:
                binding.stateEmpty.setVisibility(View.VISIBLE);
                break;
            case ERROR:
                binding.stateError.setVisibility(View.VISIBLE);
                binding.stateError.conReintento(estado.getMessage(), v -> viewModel.cargar());
                break;
        }
    }

    /**
     * Dibuja tres esqueletos, no uno: con uno solo la pantalla parecería rota,
     * y con más de tres se llena de ruido antes de tener datos.
     */
    private void mostrarEsqueleto() {
        binding.skeletonContainer.removeAllViews();
        binding.skeletonContainer.setVisibility(View.VISIBLE);
        for (int i = 0; i < 3; i++) {
            LoadingSkeletonView esqueleto = new LoadingSkeletonView(requireContext());
            binding.skeletonContainer.addView(esqueleto);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding.listHotels.setAdapter(null);
        adaptador = null;
        binding = null;
    }
}
