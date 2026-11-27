package org.iot.project.ui.superadmin.hoteles;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModel;

import org.iot.project.core.ResultCallback;
import org.iot.project.core.ServiceLocator;
import org.iot.project.core.SessionManager;
import org.iot.project.core.UiState;
import org.iot.project.models.Cuenta;
import org.iot.project.models.Hotel;
import org.iot.project.models.Role;
import org.iot.project.models.User;
import org.iot.project.utils.BusquedaTexto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Hoteles de la plataforma (RF-007, RF-008).
 *
 * <p>La lista no trae el nombre de quien administra cada hotel: el hotel guarda
 * un identificador y nada mas. Asi que son dos consultas —los hoteles y las
 * cuentas de administrador— y una fila se publica cuando han llegado las dos.
 *
 * <p>El filtro vive aqui y no en el repositorio, igual que en las otras dos
 * listas del panel: es mirar de nuevo una lista que ya esta en memoria, y
 * volver a descargarla en cada toque de chip no aporta datos nuevos.
 */
public class SuperadminHotelesViewModel extends ViewModel {

    /** Consultas que hay que reunir antes de poder publicar la lista. */
    private static final int PIEZAS = 2;

    /** Un hotel con el nombre de quien lo administra, ya cruzado. */
    public static final class FilaHotel {

        @NonNull
        public final Hotel hotel;

        /**
         * Nombre del administrador asignado y activo, o {@code null}.
         *
         * <p>Un nulo con {@link #sinAsignar} en falso no significa "no tiene
         * nadie": significa que la cuenta asignada ya no esta activa.
         */
        @Nullable
        public final String administrador;

        /** Si al hotel todavia le falta el paso de RF-008. */
        public final boolean sinAsignar;

        FilaHotel(@NonNull Hotel hotel, @Nullable String administrador, boolean sinAsignar) {
            this.hotel = hotel;
            this.administrador = administrador;
            this.sinAsignar = sinAsignar;
        }
    }

    /** Si el filtro enseña solo los que todavia no se ofrecen al cliente. */
    private boolean soloSinPublicar;

    private final MutableLiveData<UiState<List<FilaHotel>>> contenido = new MutableLiveData<>();
    private final MutableLiveData<String> consulta = new MutableLiveData<>("");
    private final Observer<Cuenta> sesion = cuenta -> revisarSesion();

    private List<Hotel> hoteles = Collections.emptyList();
    private List<User> administradores = Collections.emptyList();

    private int tanda;
    private int recibidas;
    private boolean fallo;
    private boolean cargando;
    private boolean visible;
    @Nullable private String uid;

    public SuperadminHotelesViewModel() {
        SessionManager.sesion().observeForever(sesion);
    }

    public LiveData<UiState<List<FilaHotel>>> getContenido() {
        return contenido;
    }

    public LiveData<String> getConsulta() { return consulta; }

    public boolean tieneBusqueda() { return !BusquedaTexto.normalizar(consulta.getValue()).isEmpty(); }

    public void iniciar() {
        visible = true;
        revisarSesion();
        cargar();
    }

    public void suspender() {
        visible = false;
        tanda++;
        cargando = false;
    }

    private void revisarSesion() {
        String actual = SessionManager.getRolActivo() == Role.SUPERADMIN
                ? SessionManager.getIdentidadId() : null;
        if (Objects.equals(uid, actual)) return;
        tanda++;
        uid = actual;
        cargando = false;
        hoteles = Collections.emptyList();
        administradores = Collections.emptyList();
        soloSinPublicar = false;
        contenido.setValue(UiState.loading());
        consulta.setValue("");
        if (visible) cargar();
    }

    /**
     * Que filtro esta puesto.
     *
     * <p>La pantalla lo necesita para elegir que decir cuando no hay nada que
     * enseñar: no es lo mismo "no queda ninguno sin publicar" que "no hay
     * hoteles registrados", y el filtro es quien decide cual de las dos.
     */
    public boolean isSoloSinPublicar() {
        return soloSinPublicar;
    }

    public void cargar() {
        if (!visible || cargando) {
            return;
        }
        if (uid == null) {
            contenido.setValue(UiState.error("Inicia sesión como superadministrador."));
            return;
        }
        UiState<List<FilaHotel>> actual = contenido.getValue();
        if (actual != null && (actual.isSuccess() || actual.isEmpty())) {
            return;
        }
        cargando = true;
        contenido.setValue(UiState.loading());
        pedir();
    }

    public void reintentar() {
        cargando = false;
        cargar();
    }

    /**
     * Recarga sin esqueleto, al volver a la pantalla.
     *
     * <p>Hace falta porque la barra inferior guarda el estado de cada seccion:
     * volver a Hoteles devuelve el mismo ViewModel con la lista de la ultima
     * visita, y desde entonces puede haber pasado lo que se hace en las otras
     * pantallas del panel —dar de alta un hotel, publicarlo o retirarlo desde su
     * ficha—. Sin esto, el hotel recien registrado no apareceria hasta cerrar la
     * aplicacion.
     *
     * <p>El filtro no se toca: se vuelve a pedir y se vuelve a aplicar, que es lo
     * que el usuario dejo puesto.
     */
    public void refrescarEnSilencio() {
        if (!visible || cargando || uid == null) return;
        UiState<List<FilaHotel>> actual = contenido.getValue();
        if (actual == null || !(actual.isSuccess() || actual.isEmpty())) {
            return;
        }
        cargando = true;
        pedir();
    }

    /** Un alta propia invalida incluso una consulta que hubiera empezado antes. */
    public void refrescarTrasAlta() {
        contenido.setValue(UiState.loading());
        if (visible && uid != null) {
            cargando = true;
            pedir();
        }
    }

    private void pedir() {
        int mia = ++tanda;
        final String cuenta = uid;
        recibidas = 0;
        fallo = false;
        hoteles = Collections.emptyList();
        administradores = Collections.emptyList();

        ServiceLocator.superadmin().hoteles(new ResultCallback<List<Hotel>>() {
            @Override
            public void onExito(@NonNull List<Hotel> datos) {
                if (!vigente(mia, cuenta)) {
                    return;
                }
                hoteles = datos;
                pieza();
            }

            @Override
            public void onError(@NonNull String mensaje) {
                if (vigente(mia, cuenta)) {
                    fallar(mensaje);
                }
            }
        });

        ServiceLocator.superadmin().administradores(new ResultCallback<List<User>>() {
            @Override
            public void onExito(@NonNull List<User> datos) {
                if (!vigente(mia, cuenta)) {
                    return;
                }
                administradores = datos;
                pieza();
            }

            @Override
            public void onError(@NonNull String mensaje) {
                if (vigente(mia, cuenta)) {
                    fallar(mensaje);
                }
            }
        });
    }

    /** Una de las dos consultas ya llego. */
    private void pieza() {
        if (fallo) {
            return;
        }
        recibidas++;
        if (recibidas < PIEZAS) {
            return;
        }
        cargando = false;
        publicar();
    }

    /** El filtro de la lista: todos, o solo los que no se ofrecen al cliente. */
    public void filtrar(boolean soloSinPublicar) {
        this.soloSinPublicar = soloSinPublicar;
        UiState<List<FilaHotel>> actual = contenido.getValue();
        if (!cargando && actual != null && (actual.isSuccess() || actual.isEmpty())) {
            publicar();
        }
    }

    public void buscar(@Nullable String texto) {
        String nueva = texto == null ? "" : texto;
        if (Objects.equals(consulta.getValue(), nueva)) return;
        consulta.setValue(nueva);
        UiState<List<FilaHotel>> actual = contenido.getValue();
        if (!cargando && actual != null && (actual.isSuccess() || actual.isEmpty())) publicar();
    }

    static List<FilaHotel> seleccionar(@NonNull List<Hotel> hoteles,
                                      @NonNull List<User> administradores,
                                      boolean soloSinPublicar, @Nullable String consulta) {
        List<FilaHotel> visibles = new ArrayList<>();
        for (Hotel hotel : hoteles) {
            String administrador = Administradores.nombreDe(hotel, administradores);
            if ((!soloSinPublicar || !hotel.isPublicado())
                    && BusquedaTexto.coincide(consulta, hotel.getNombre(), hotel.getCiudad(),
                    hotel.getDistrito(), hotel.getDireccion(), hotel.getId(), administrador,
                    hotel.getAdministradorId())) {
                visibles.add(new FilaHotel(hotel, administrador, Administradores.sinAsignar(hotel)));
            }
        }
        return visibles;
    }

    private void publicar() {
        List<FilaHotel> visibles = seleccionar(hoteles, administradores, soloSinPublicar,
                consulta.getValue());
        contenido.setValue(visibles.isEmpty()
                ? UiState.<List<FilaHotel>>empty()
                : UiState.success(visibles));
    }

    private void fallar(@NonNull String mensaje) {
        if (fallo) {
            return;
        }
        fallo = true;
        cargando = false;
        contenido.setValue(UiState.error(mensaje));
    }

    private boolean vigente(int solicitud, @Nullable String cuenta) {
        return visible && solicitud == tanda && cuenta != null && cuenta.equals(uid)
                && cuenta.equals(SessionManager.getIdentidadId())
                && SessionManager.getRolActivo() == Role.SUPERADMIN;
    }

    @Override protected void onCleared() {
        suspender();
        SessionManager.sesion().removeObserver(sesion);
    }
}
