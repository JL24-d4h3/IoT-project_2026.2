package org.iot.project.ui.superadmin.home;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.google.android.material.snackbar.Snackbar;

import org.iot.project.R;
import org.iot.project.core.UiState;
import org.iot.project.core.SessionManager;
import org.iot.project.databinding.FragmentSuperadminHomeBinding;
import org.iot.project.models.ResumenSuperadmin;
import org.iot.project.models.Role;
import org.iot.project.ui.superadmin.bitacora.BitacoraAdapter;
import org.iot.project.utils.InsetUtils;

import java.util.Collections;

/**
 * Portada del superadministrador (§47).
 *
 * <p>Es lo primero que ve al entrar y responde a dos preguntas: como esta la
 * plataforma y que espera una decision suya. Crear hotel tiene un acceso fijo
 * sobre el tablero, disponible tambien mientras las cifras cargan o fallan.
 *
 * <p>Las cifras se leen como "activos de totales" y no como un numero suelto:
 * "12 usuarios" no dice si son todos o la mitad, y la mitad es precisamente lo
 * que el superadministrador necesita saber.
 *
 * <p>El aviso de pendientes no se esconde cuando no hay ninguno. Un bloque que
 * desaparece deja la duda de si no hay nada o si el tablero no cargo; la
 * tarjeta se queda, cambia el titulo y dice que no hay nada.
 *
 * <p>Es tambien la puerta a la bitacora, que no cabe en la barra: los ultimos
 * movimientos se leen aqui y el boton de debajo abre la lista entera. Quien
 * quiera el detalle de uno de esos movimientos no tiene que saber en que
 * seccion vive: lo tiene a la vista donde lo leyo.
 */
public class SuperadminHomeFragment extends Fragment {

    public static final String CLAVE_ADMINISTRADOR_REGISTRADO = "administradorRegistrado";

    private FragmentSuperadminHomeBinding binding;
    private SuperadminHomeViewModel viewModel;
    private BitacoraAdapter ultimos;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflador, @Nullable ViewGroup contenedor,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSuperadminHomeBinding.inflate(inflador, contenedor, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View vista, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(vista, savedInstanceState);
        InsetUtils.applyTopPadding(binding.saHeader);

        binding.saHeader.setTitulo(R.string.sa_titulo_inicio);
        viewModel = new ViewModelProvider(this).get(SuperadminHomeViewModel.class);
        binding.saInicioCrearHotel.setOnClickListener(v -> crearHotel());
        binding.saInicioCrearAdministrador.setOnClickListener(v -> crearAdministrador());
        androidx.navigation.NavBackStackEntry entrada = Navigation.findNavController(vista).getCurrentBackStackEntry();
        if (entrada != null) entrada.getSavedStateHandle().<String>getLiveData(CLAVE_ADMINISTRADOR_REGISTRADO)
                .observe(getViewLifecycleOwner(), nombre -> {
                    if (nombre == null) return;
                    entrada.getSavedStateHandle().remove(CLAVE_ADMINISTRADOR_REGISTRADO);
                    Snackbar.make(binding.getRoot(), getString(R.string.sa_admin_alta_exito, nombre),
                            Snackbar.LENGTH_LONG).show();
                    viewModel.reintentar();
                });

        // Esta cabecera no lleva accion: el cerrar sesion vive en el perfil,
        // con los otros roles, y no hace falta tenerlo dos veces. Antes estaba
        // aqui porque no habia perfil, y eso dejaba sin salida a quien estuviera
        // en cualquiera de las otras cuatro secciones.

        ultimos = new BitacoraAdapter();
        binding.saUltimos.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.saUltimos.setAdapter(ultimos);

        binding.saPendientesConductoresAccion.setOnClickListener(
                v -> irA(R.id.superadminConductoresFragment));
        binding.saPendientesHotelesAccion.setOnClickListener(
                v -> irA(R.id.superadminHotelesFragment));
        binding.saVerAuditoria.setOnClickListener(v -> irA(R.id.superadminBitacoraFragment));

        viewModel.getContenido().observe(getViewLifecycleOwner(), this::pintar);
        SessionManager.sesion().observe(getViewLifecycleOwner(), cuenta -> viewModel.iniciar());
    }

    @Override
    public void onStart() {
        super.onStart();
        viewModel.iniciar();
    }

    @Override
    public void onResume() {
        super.onResume();
        binding.saInicioCrearHotel.setEnabled(true);
        binding.saInicioCrearAdministrador.setEnabled(true);
    }

    @Override
    public void onStop() {
        viewModel.suspender();
        super.onStop();
    }

    // ------------------------------------------------------------------ Pinta

    private void pintar(@NonNull UiState<ResumenSuperadmin> estado) {
        switch (estado.getStatus()) {
            case LOADING:
                mostrar(false, true, false);
                break;
            case SUCCESS:
                mostrar(true, false, false);
                llenar(estado.requireData());
                break;
            case EMPTY:
                // Una plataforma sin nada dentro sigue siendo una plataforma: las
                // cifras son ceros y la bitacora esta vacia, pero el tablero se
                // dibuja igual. Por eso este caso se pinta como el exito.
                mostrar(true, false, false);
                llenar(estado.requireData());
                break;
            case ERROR:
            default:
                mostrar(false, false, true);
                binding.saError.conReintento(estado.getMessage(), v -> viewModel.reintentar());
                break;
        }
    }

    private void mostrar(boolean contenido, boolean esqueleto, boolean error) {
        binding.saContenido.setVisibility(contenido ? View.VISIBLE : View.GONE);
        binding.saEsqueleto.setVisibility(esqueleto ? View.VISIBLE : View.GONE);
        binding.saError.setVisibility(error ? View.VISIBLE : View.GONE);
    }

    private void llenar(@NonNull ResumenSuperadmin resumen) {
        binding.saStatUsuarios.setDato(R.string.sa_stat_usuarios,
                deTotales(resumen.getUsuariosActivos(), resumen.getUsuariosTotales()));
        binding.saStatConductores.setDato(R.string.sa_stat_conductores,
                deTotales(resumen.getConductoresHabilitados(), resumen.getConductoresTotales()));
        binding.saStatHoteles.setDato(R.string.sa_stat_hoteles,
                deTotales(resumen.getHotelesPublicados(), resumen.getHotelesTotales()));
        binding.saStatPendientes.setDato(R.string.sa_stat_pendientes,
                resumen.getConductoresPendientes() < 0 ? "—" : String.valueOf(resumen.getConductoresPendientes()));

        pintarPendientes(resumen);
        pintarUltimos(resumen);
    }

    @NonNull
    private CharSequence deTotales(int parte, int total) {
        if (parte < 0 || total < 0) return "—";
        return getString(R.string.sa_de_total, parte, total);
    }

    /**
     * El aviso de pendientes, con una fila por cada cosa que espera.
     *
     * <p>Cada fila lleva su propio acceso porque son dos destinos distintos:
     * mandar a Conductores a quien tiene un hotel sin administrador seria
     * mandarlo a un sitio donde no esta lo que le falta.
     */
    private void pintarPendientes(@NonNull ResumenSuperadmin resumen) {
        int conductores = resumen.getConductoresPendientes();
        int hoteles = resumen.getHotelesSinAdministrador();
        boolean hayConductores = conductores > 0;
        boolean hayHoteles = hoteles > 0;
        boolean conductoresSinConsultar = conductores < 0;

        binding.saPendientesTitulo.setText(hayConductores || hayHoteles
                ? R.string.sa_pendientes_titulo
                : conductoresSinConsultar ? R.string.sa_resumen_estado_asignaciones
                : R.string.sa_sin_pendientes_titulo);

        binding.saPendientesConductores.setVisibility(hayConductores ? View.VISIBLE : View.GONE);
        if (hayConductores) {
            binding.saPendientesConductoresTexto.setText(getResources()
                    .getQuantityString(R.plurals.sa_conductores_pendientes, conductores, conductores));
        }

        binding.saPendientesHoteles.setVisibility(hayHoteles ? View.VISIBLE : View.GONE);
        binding.saPendientesHotelesTexto.setText(getResources()
                .getQuantityString(R.plurals.sa_hoteles_sin_administrador, hoteles, hoteles));

        binding.saPendientesVacio.setVisibility(
                hayConductores || hayHoteles ? View.GONE : View.VISIBLE);
        binding.saPendientesVacio.setText(conductoresSinConsultar
                ? R.string.sa_resumen_aprobaciones_proximamente
                : R.string.sa_sin_pendientes_mensaje);
    }

    /**
     * Los ultimos movimientos.
     *
     * <p>Cuantos son un adelanto y cuantos la lista entera lo decide el
     * repositorio, que es quien sabe que la portada solo enseña unos pocos.
     * Recortar aqui seria tener la misma regla escrita en dos sitios.
     *
     * <p>Sin ninguno, la lista se va y queda solo el titulo: la frase de vacio no
     * hace falta, porque "Ultimos movimientos" sobre una lista vacia ya dice que
     * no ha pasado nada todavia.
     */
    private void pintarUltimos(@NonNull ResumenSuperadmin resumen) {
        boolean hay = !resumen.getUltimos().isEmpty();
        binding.saUltimos.setVisibility(hay ? View.VISIBLE : View.GONE);
        ultimos.submitList(hay ? resumen.getUltimos() : Collections.emptyList());
    }

    private void irA(@IdRes int destino) {
        Navigation.findNavController(requireView()).navigate(destino);
    }

    private void crearHotel() {
        NavController controlador = Navigation.findNavController(requireView());
        if (SessionManager.getRolActivo() != Role.SUPERADMIN
                || controlador.getCurrentDestination() == null
                || controlador.getCurrentDestination().getId() != R.id.superadminHomeFragment) {
            return;
        }
        binding.saInicioCrearHotel.setEnabled(false);
        // La lista queda debajo del alta para recibir el hotel creado y refrescarse.
        controlador.navigate(R.id.superadminHotelesFragment);
        controlador.navigate(R.id.superadminAltaHotelFragment);
    }

    private void crearAdministrador() {
        NavController nav = Navigation.findNavController(requireView());
        if (SessionManager.getRolActivo() != Role.SUPERADMIN || nav.getCurrentDestination() == null
                || nav.getCurrentDestination().getId() != R.id.superadminHomeFragment) return;
        binding.saInicioCrearAdministrador.setEnabled(false);
        nav.navigate(R.id.superadminAltaAdministradorFragment);
    }

    @Override
    public void onDestroyView() {
        viewModel.suspender();
        super.onDestroyView();
        // El adaptador se suelta antes que el binding: si el RecyclerView
        // conservara las vistas, seguirian apuntando a un binding ya liberado.
        binding.saUltimos.setAdapter(null);
        ultimos = null;
        binding = null;
    }
}
