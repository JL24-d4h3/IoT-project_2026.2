package org.iot.project.ui.admin.habitaciones;

import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;
import com.google.firebase.FirebaseApp;
import org.iot.project.core.ResultCallback;
import org.iot.project.core.SessionManager;
import org.iot.project.data.firebase.HotelFirebase;
import org.iot.project.data.repository.FotosHabitacionRepository;
import org.iot.project.data.rest.FotosHabitacionApiRepository;
import org.iot.project.models.Role;
import org.iot.project.models.Room;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** La cola pertenece a la hoja y conserva los UUID al restaurar el proceso. */
public final class FotosHabitacionViewModel extends ViewModel {
    interface Sesion { String uid(); String hotel(); boolean administrador(); }
    private final FotosHabitacionRepository repositorio;
    private final Sesion sesion;
    private final SavedStateHandle guardado;
    private final ColaFotosHabitacion cola = new ColaFotosHabitacion();
    private final MutableLiveData<ColaFotosHabitacion.Estado> estado = new MutableLiveData<>();
    private final MutableLiveData<Room> habitacion = new MutableLiveData<>();
    private long generacion;
    private String usuarioHabitacion;
    private Consumer<Boolean> alPendientes;

    public FotosHabitacionViewModel(SavedStateHandle guardado) {
        this(guardado, new FotosHabitacionApiRepository(FirebaseApp.getInstance().getApplicationContext()), new Sesion() {
            public String uid() { return SessionManager.getUsuarioId(); }
            public String hotel() { return SessionManager.getHotelAdministrado(); }
            public boolean administrador() { return SessionManager.getRolActivo() == Role.ADMIN_HOTEL; }
        });
    }

    FotosHabitacionViewModel(SavedStateHandle guardado, FotosHabitacionRepository repositorio, Sesion sesion) {
        this.guardado = guardado; this.repositorio = repositorio; this.sesion = sesion;
        cola.restaurar(guardado.get("usuario"), guardado.get("destino"), guardado.get("ids"),
                guardado.get("uris"), guardado.contains("confirmadas") ? guardado.get("confirmadas") : 0);
        publicar();
    }

    LiveData<ColaFotosHabitacion.Estado> getEstado() { return estado; }
    LiveData<Room> getHabitacion() { return habitacion; }
    void alPendientes(Consumer<Boolean> listener) { alPendientes = listener; listener.accept(pendientes()); }
    boolean enviando() { return cola.estado().enviando; }
    boolean pendientes() { return cola.pendientes(); }
    int disponibles() { Room room = habitacion.getValue(); return room == null ? 0 : Math.max(0, HotelFirebase.MAX_FOTOS_HABITACION - room.getFotos().size()); }

    void preparar(Room room) {
        if (room == null || !vigente(sesion.uid(), room.getHotelId())) return;
        if (cola.estado().total > 0 && !cola.contexto(sesion.uid(), destino(room))) {
            generacion++; cola.limpiar(); publicar();
        }
        // Un callback del listado anterior no reemplaza el resultado de una subida en curso.
        if (!enviando() && room != habitacion.getValue()) {
            usuarioHabitacion = sesion.uid();
            habitacion.setValue(room);
        }
    }

    boolean subir(List<Uri> imagenes) {
        Room room = habitacion.getValue();
        if (room == null || !vigente(usuarioHabitacion, room.getHotelId()) || enviando()) return false;
        ArrayList<String> uris = new ArrayList<>();
        for (Uri uri : imagenes) if (uri != null) uris.add(uri.toString());
        try { cola.preparar(sesion.uid(), destino(room), uris, disponibles()); }
        catch (IllegalArgumentException fallo) { return false; }
        publicar(); siguiente(++generacion); return true;
    }

    void reintentar() {
        Room room = habitacion.getValue();
        if (room != null && cola.contexto(sesion.uid(), destino(room)) && vigente(sesion.uid(), room.getHotelId())
                && !enviando() && pendientes()) siguiente(++generacion);
    }

    void descartar() { if (cola.descartar()) { generacion++; publicar(); } }

    private void siguiente(long version) {
        Room room = habitacion.getValue();
        if (room == null) return;
        ColaFotosHabitacion.Entrada entrada = cola.iniciar();
        if (entrada == null) return;
        String uid = cola.usuario(), hotelId = room.getHotelId(), roomId = room.getId();
        publicar();
        repositorio.subir(hotelId, roomId, entrada.solicitudId, Uri.parse(entrada.uri), new ResultCallback<Room>() {
            @Override public void onExito(@NonNull Room respuesta) {
                if (!aceptar(version, uid, hotelId)) return;
                if (!roomId.equals(respuesta.getId()) || !hotelId.equals(respuesta.getHotelId())) {
                    onError("El servidor confirmó una habitación diferente. Actualiza sus datos."); return;
                }
                if (!cola.confirmar(entrada.solicitudId)) return;
                habitacion.setValue(respuesta); publicar();
                if (pendientes()) siguiente(version);
            }
            @Override public void onError(@NonNull String mensaje) {
                if (aceptar(version, uid, hotelId) && cola.fallar(entrada.solicitudId, mensaje)) publicar();
            }
        });
    }

    private boolean aceptar(long version, String uid, String hotelId) {
        if (version != generacion) return false;
        if (vigente(uid, hotelId)) return true;
        generacion++; cola.limpiar(); usuarioHabitacion = null; habitacion.setValue(null); publicar(); return false;
    }

    private boolean vigente(String uid, String hotelId) {
        return uid != null && Objects.equals(uid, sesion.uid()) && Objects.equals(hotelId, sesion.hotel()) && sesion.administrador();
    }
    private static String destino(Room room) { return room.getHotelId() + "\0" + room.getId(); }

    private void publicar() {
        ArrayList<String> ids = new ArrayList<>(), uris = new ArrayList<>();
        for (ColaFotosHabitacion.Entrada entrada : cola.entradas()) { ids.add(entrada.solicitudId); uris.add(entrada.uri); }
        guardado.set("usuario", cola.usuario()); guardado.set("destino", cola.hotel());
        guardado.set("ids", ids); guardado.set("uris", uris); guardado.set("confirmadas", cola.estado().confirmadas);
        if (alPendientes != null) alPendientes.accept(cola.pendientes());
        estado.setValue(cola.estado());
    }
    @Override protected void onCleared() {
        generacion++;
        if (alPendientes != null) alPendientes.accept(false);
        alPendientes = null;
        super.onCleared();
    }
}
