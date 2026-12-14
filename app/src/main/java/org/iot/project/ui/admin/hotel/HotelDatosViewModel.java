package org.iot.project.ui.admin.hotel;

import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import com.google.firebase.FirebaseApp;

import org.iot.project.core.ResultCallback;
import org.iot.project.core.ServiceLocator;
import org.iot.project.core.SessionManager;
import org.iot.project.core.UiState;
import org.iot.project.data.firebase.HotelFirebase;
import org.iot.project.data.repository.FotosHotelRepository;
import org.iot.project.data.rest.FotosHotelApiRepository;
import org.iot.project.models.Hotel;
import org.iot.project.models.NearbyPlace;
import org.iot.project.models.Role;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Ficha compartida por las hojas; permite una escritura de hotel a la vez. */
public class HotelDatosViewModel extends ViewModel {
    interface SesionFotos {
        String usuario();
        String hotel();
        boolean esAdministrador();
    }
    private final MutableLiveData<UiState<Hotel>> hotel = new MutableLiveData<>();
    private final MutableLiveData<UiState<Hotel>> guardado = new MutableLiveData<>();
    private final MutableLiveData<UiState<Hotel>> foto = new MutableLiveData<>();
    private final MutableLiveData<UiState<Hotel>> lugar = new MutableLiveData<>();
    private final MutableLiveData<UiState<Hotel>> publicacion = new MutableLiveData<>();
    private final MutableLiveData<Boolean> ocupado = new MutableLiveData<>(false);
    private final MutableLiveData<ColaFotosHotel.Estado> subidaFotos = new MutableLiveData<>();
    private final ColaFotosHotel colaFotos = new ColaFotosHotel();
    private final SavedStateHandle estadoFotos;
    private final FotosHotelRepository fotosDispositivo;
    private final SesionFotos sesionFotos;
    private long generacionFotos;
    private boolean cargando;
    private boolean escribiendo;
    private boolean ultimaFotoAgregada = true;
    private long consulta;

    public HotelDatosViewModel(@NonNull SavedStateHandle estado) {
        this(estado, new FotosHotelApiRepository(FirebaseApp.getInstance().getApplicationContext()), new SesionFotos() {
            @Override public String usuario() { return SessionManager.getUsuarioId(); }
            @Override public String hotel() { return SessionManager.getHotelAdministrado(); }
            @Override public boolean esAdministrador() { return SessionManager.getRolActivo() == Role.ADMIN_HOTEL; }
        });
    }

    HotelDatosViewModel(SavedStateHandle estado, FotosHotelRepository repositorio, SesionFotos sesion) {
        estadoFotos = estado;
        fotosDispositivo = repositorio;
        sesionFotos = sesion;
        colaFotos.restaurar(estado.get("fotosUsuario"), estado.get("fotosHotel"),
                estado.get("fotosIds"), estado.get("fotosUris"),
                estado.contains("fotosConfirmadas") ? estado.get("fotosConfirmadas") : 0);
        subidaFotos.setValue(colaFotos.estado());
    }

    public LiveData<UiState<Hotel>> getHotel() { return hotel; }
    public LiveData<UiState<Hotel>> getGuardado() { return guardado; }
    public LiveData<UiState<Hotel>> getFoto() { return foto; }
    public LiveData<UiState<Hotel>> getLugar() { return lugar; }
    public LiveData<UiState<Hotel>> getPublicacion() { return publicacion; }
    public LiveData<Boolean> getOcupado() { return ocupado; }
    public boolean estaEscribiendo() { return escribiendo; }
    public boolean fueFotoAgregada() { return ultimaFotoAgregada; }
    LiveData<ColaFotosHotel.Estado> getSubidaFotos() { return subidaFotos; }
    public boolean tieneFotosPendientes() { return colaFotos.pendientes(); }
    public int cantidadFotosSubidas() { return colaFotos.estado().confirmadas; }

    public boolean puedeModificar() {
        UiState<Hotel> actual = hotel.getValue();
        return sesionFotos.esAdministrador() && !cargando && !escribiendo && actual != null && actual.isSuccess()
                && actual.getData() != null && actual.getData().getId().equals(getHotelId());
    }

    @Nullable
    public String getHotelId() { return sesionFotos.hotel(); }

    public void cargar() {
        UiState<Hotel> actual = hotel.getValue();
        if (actual != null && actual.isSuccess() && actual.getData() != null
                && actual.getData().getId().equals(getHotelId())) return;
        solicitar(false);
    }

    public void recargar() { solicitar(false); }

    /** Al volver de Habitaciones/Servicios se vuelve a comprobar el agregado. */
    public void refrescarAlVolver() { solicitar(true); }

    private void solicitar(boolean silencioso) {
        if (cargando || escribiendo) return;
        comprobarContextoFotos();
        String hotelId = getHotelId();
        if (hotelId == null) {
            hotel.setValue(UiState.error("Todavía no tienes un hotel asignado."));
            return;
        }
        String uid = sesionFotos.usuario();
        long mia = ++consulta;
        cargando = true;
        ocupado.setValue(true);
        UiState<Hotel> anterior = hotel.getValue();
        if (!silencioso || anterior == null || !anterior.isSuccess()
                || anterior.getData() == null || !hotelId.equals(anterior.getData().getId())) {
            hotel.setValue(UiState.loading());
        }
        ServiceLocator.hoteles().obtener(hotelId, new ResultCallback<Hotel>() {
            @Override
            public void onExito(@NonNull Hotel datos) {
                if (mia != consulta) return;
                cargando = false;
                hotel.setValue(vigente(uid, hotelId) ? UiState.success(datos)
                        : UiState.error("Tu asignación cambió. Vuelve a abrir los datos del hotel."));
                ocupado.setValue(false);
            }

            @Override
            public void onError(@NonNull String mensaje) {
                if (mia != consulta) return;
                cargando = false;
                hotel.setValue(UiState.error(mensaje));
                ocupado.setValue(false);
            }
        });
    }

    public void guardarDatos(@NonNull String nombre, @NonNull String descripcion,
                             @NonNull String direccion, double latitud, double longitud) {
        String id = iniciar(guardado);
        if (id == null) return;
        ServiceLocator.gestion().actualizarDatos(id, nombre, descripcion, direccion,
                latitud, longitud, respuesta(id, guardado));
    }

    public void guardarDatos(@NonNull String nombre, @NonNull String descripcion,
                             @NonNull String direccion, @NonNull String ciudad, @NonNull String distrito,
                             double latitud, double longitud) {
        String id = iniciar(guardado);
        if (id == null) return;
        ServiceLocator.gestion().actualizarDatos(id, nombre, descripcion, direccion, ciudad, distrito,
                latitud, longitud, respuesta(id, guardado));
    }

    public void guardarDatos(@NonNull String nombre, @NonNull String descripcion,
                             @NonNull String direccion, @NonNull String ciudad, @NonNull String distrito,
                             double montoMinimoTaxi, double latitud, double longitud) {
        String id = iniciar(guardado);
        if (id == null) return;
        ServiceLocator.gestion().actualizarDatos(id, nombre, descripcion, direccion, ciudad, distrito,
                montoMinimoTaxi, latitud, longitud, respuesta(id, guardado));
    }

    public void agregarFoto(@NonNull String url) {
        String id = iniciar(foto);
        if (id == null) return;
        ultimaFotoAgregada = true;
        ServiceLocator.gestion().agregarFoto(id, url, respuesta(id, foto));
    }

    /** Solo conserva URIs otorgadas por Photo Picker; cada solicitud tiene su UUID estable. */
    public boolean subirFotos(@NonNull List<Uri> imagenes) {
        comprobarContextoFotos();
        if (!puedeModificar() || imagenes.isEmpty()) return false;
        Hotel actual = hotel.getValue().requireData();
        List<String> uris = new ArrayList<>();
        for (Uri imagen : imagenes) if (imagen != null) uris.add(imagen.toString());
        try {
            colaFotos.preparar(sesionFotos.usuario(), actual.getId(), uris,
                    HotelFirebase.MAX_FOTOS - actual.getFotos().size());
        } catch (IllegalArgumentException fallo) {
            foto.setValue(UiState.error(fallo.getMessage()));
            return true;
        }
        guardarCola();
        comenzarSubida();
        return true;
    }

    public void reintentarFotos() {
        comprobarContextoFotos();
        if (puedeModificar() && colaFotos.pendientes()) comenzarSubida();
    }

    public void descartarFotosPendientes() {
        if (escribiendo || !colaFotos.descartar()) return;
        ++generacionFotos;
        guardarCola();
        limpiarFoto();
        // Una respuesta perdida no demuestra que el servidor no haya guardado la foto.
        recargar();
    }

    private void comenzarSubida() {
        String id = iniciar(foto);
        if (id == null) return;
        ultimaFotoAgregada = true;
        long version = ++generacionFotos;
        enviarSiguiente(version);
    }

    private void enviarSiguiente(long version) {
        ColaFotosHotel.Entrada entrada = colaFotos.iniciar();
        if (entrada == null) { escribiendo = false; ocupado.setValue(false); return; }
        String uid = colaFotos.usuario(), id = colaFotos.hotel();
        guardarCola();
        fotosDispositivo.subir(id, entrada.solicitudId, Uri.parse(entrada.uri), new ResultCallback<Hotel>() {
            @Override public void onExito(@NonNull Hotel actualizado) {
                if (!subidaVigente(version, uid, id)) return;
                if (!id.equals(actualizado.getId())) { onError("El servidor devolvió un hotel diferente. Actualiza la ficha antes de reintentar."); return; }
                if (!colaFotos.confirmar(entrada.solicitudId)) return;
                hotel.setValue(UiState.success(actualizado));
                guardarCola();
                if (colaFotos.pendientes()) enviarSiguiente(version);
                else {
                    escribiendo = false;
                    ocupado.setValue(false);
                    foto.setValue(UiState.success(actualizado));
                }
            }
            @Override public void onError(@NonNull String mensaje) {
                if (!subidaVigente(version, uid, id)) return;
                if (!colaFotos.fallar(entrada.solicitudId, mensaje)) return;
                escribiendo = false;
                ocupado.setValue(false);
                guardarCola();
                foto.setValue(UiState.error(mensaje));
            }
        });
    }

    private boolean subidaVigente(long version, String uid, String id) {
        if (version != generacionFotos) return false;
        if (vigente(uid, id) && sesionFotos.esAdministrador()) return true;
        ++generacionFotos;
        colaFotos.limpiar();
        escribiendo = false;
        ocupado.setValue(false);
        guardarCola();
        foto.setValue(UiState.error("Tu cuenta o la asignación del hotel cambió. Vuelve a abrir la ficha."));
        return false;
    }

    private void comprobarContextoFotos() {
        if (colaFotos.estado().total == 0 || colaFotos.contexto(sesionFotos.usuario(), getHotelId())) return;
        ++generacionFotos;
        colaFotos.limpiar();
        guardarCola();
    }

    private void guardarCola() {
        ArrayList<String> ids = new ArrayList<>(), uris = new ArrayList<>();
        for (ColaFotosHotel.Entrada entrada : colaFotos.entradas()) { ids.add(entrada.solicitudId); uris.add(entrada.uri); }
        estadoFotos.set("fotosUsuario", colaFotos.usuario()); estadoFotos.set("fotosHotel", colaFotos.hotel());
        estadoFotos.set("fotosIds", ids); estadoFotos.set("fotosUris", uris);
        estadoFotos.set("fotosConfirmadas", colaFotos.estado().confirmadas);
        subidaFotos.setValue(colaFotos.estado());
    }

    public void quitarFoto(@NonNull String url) {
        String id = iniciar(foto);
        if (id == null) return;
        ultimaFotoAgregada = false;
        ServiceLocator.gestion().quitarFoto(id, url, respuesta(id, foto));
    }

    public void agregarLugar(@NonNull NearbyPlace nuevo) {
        String id = iniciar(lugar);
        if (id == null) return;
        ServiceLocator.gestion().agregarLugarCercano(id, nuevo, respuesta(id, lugar));
    }

    public void cambiarPublicacion(boolean publicado) {
        String id = iniciar(publicacion);
        if (id == null) return;
        ServiceLocator.gestion().cambiarPublicacion(id, publicado, respuesta(id, publicacion));
    }

    @Nullable
    private String iniciar(MutableLiveData<UiState<Hotel>> canal) {
        if (escribiendo || cargando) return null;
        String id = getHotelId();
        if (id == null) {
            canal.setValue(UiState.error("Todavía no tienes un hotel asignado."));
            return null;
        }
        if (!puedeModificar()) return null;
        escribiendo = true;
        ++consulta;
        ocupado.setValue(true);
        canal.setValue(UiState.loading());
        return id;
    }

    private ResultCallback<Hotel> respuesta(String id, MutableLiveData<UiState<Hotel>> canal) {
        String uid = sesionFotos.usuario();
        return new ResultCallback<Hotel>() {
            @Override
            public void onExito(@NonNull Hotel datos) {
                escribiendo = false;
                if (vigente(uid, id)) {
                    hotel.setValue(UiState.success(datos));
                    ocupado.setValue(false);
                    canal.setValue(UiState.success(datos));
                } else {
                    ocupado.setValue(false);
                    canal.setValue(UiState.error("Tu asignación cambió. Vuelve a abrir los datos del hotel."));
                }
            }

            @Override
            public void onError(@NonNull String mensaje) {
                escribiendo = false;
                ocupado.setValue(false);
                canal.setValue(UiState.error(mensaje));
            }
        };
    }

    private boolean vigente(String uid, String id) {
        return uid != null && Objects.equals(uid, sesionFotos.usuario())
                && id.equals(getHotelId());
    }

    @Override protected void onCleared() { ++consulta; ++generacionFotos; }

    public void limpiarGuardado() { limpiar(guardado); }
    public void limpiarFoto() { limpiar(foto); }
    public void limpiarLugar() { limpiar(lugar); }
    public void limpiarPublicacion() { limpiar(publicacion); }

    /** Recrear una hoja nunca cancela el estado de una escritura en curso. */
    private void limpiar(MutableLiveData<UiState<Hotel>> canal) {
        UiState<Hotel> actual = canal.getValue();
        if (actual == null || !actual.isLoading()) canal.setValue(null);
    }
}
