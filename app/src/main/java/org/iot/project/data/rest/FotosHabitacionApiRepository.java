package org.iot.project.data.rest;

import android.content.Context;
import android.net.Uri;
import androidx.annotation.NonNull;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import org.iot.project.core.ResultCallback;
import org.iot.project.core.ServiceLocator;
import org.iot.project.core.SessionManager;
import org.iot.project.data.repository.FotosHabitacionRepository;
import org.iot.project.models.Hotel;
import org.iot.project.models.Room;
import org.iot.project.models.Role;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.UUID;

/** Credenciales Firebase al servidor; nunca incluye el secreto de Cloudinary en Android. */
public final class FotosHabitacionApiRepository implements FotosHabitacionRepository {
    private static final String SESION = "Tu sesión o asignación cambió. Vuelve a abrir la habitación.";
    private final Context contexto;
    public FotosHabitacionApiRepository(Context contexto) { this.contexto = contexto.getApplicationContext(); }

    @Override public void subir(String hotelId, String habitacionId, String solicitudId, Uri imagen, ResultCallback<Room> callback) {
        FirebaseUser usuario = FirebaseAuth.getInstance().getCurrentUser();
        String uid = usuario == null ? null : usuario.getUid();
        if (!vigente(uid, hotelId)) { callback.onError(SESION); return; }
        try {
            if (habitacionId == null || habitacionId.isBlank() || habitacionId.contains("/") || habitacionId.length() > 200
                    || hotelId == null || hotelId.isBlank() || hotelId.contains("/") || hotelId.length() > 200
                    || imagen == null || !"content".equals(imagen.getScheme())
                    || !UUID.fromString(solicitudId).toString().equals(solicitudId)) throw new IllegalArgumentException();
        } catch (RuntimeException invalido) { callback.onError("Selecciona una fotografía válida del dispositivo."); return; }
        try {
            usuario.getIdToken(false).addOnCompleteListener(resultado -> {
                if (!vigente(uid, hotelId)) { callback.onError(SESION); return; }
                String token = resultado.isSuccessful() && resultado.getResult() != null ? resultado.getResult().getToken() : null;
                if (token == null || token.isBlank() || token.length() > 16384 || token.contains("\r") || token.contains("\n")) {
                    callback.onError("No pudimos verificar tu sesión para subir las fotos."); return;
                }
                TaxistasApi.ejecutar(() -> {
                    if (!vigente(uid, hotelId)) throw new IllegalArgumentException(SESION);
                    File cache;
                    byte[] bytes;
                    try {
                        cache = archivoPendiente(uid, hotelId, habitacionId, solicitudId, imagen);
                        bytes = preparar(cache, imagen);
                    } catch (IllegalArgumentException invalida) { throw invalida; }
                    catch (Exception fallo) {
                        throw new IllegalArgumentException("No pudimos preparar la foto. Revisa el espacio disponible y vuelve a seleccionarla.");
                    }
                    if (!vigente(uid, hotelId)) throw new IllegalArgumentException(SESION);
                    String ruta = "/api/hoteles/" + URLEncoder.encode(hotelId, StandardCharsets.UTF_8).replace("+", "%20") + "/habitaciones/" + URLEncoder.encode(habitacionId, StandardCharsets.UTF_8).replace("+", "%20") + "/fotos";
                    String url = FotosHabitacionJson.confirmar(TaxistasApi.getInstancia().subirFotoHotel(ruta, solicitudId, bytes, token), hotelId, habitacionId, solicitudId);
                    return new Confirmacion(cache, url);
                }, new ResultCallback<Confirmacion>() {
                    @Override public void onExito(@NonNull Confirmacion confirmacion) {
                        if (!vigente(uid, hotelId)) { callback.onError(SESION); return; }
                        ServiceLocator.hoteles().obtener(hotelId, new ResultCallback<Hotel>() {
                            @Override public void onExito(@NonNull Hotel hotel) {
                                if (!vigente(uid, hotelId)) { callback.onError(SESION); return; }
                                Room habitacion = null;
                                for (Room candidata : hotel.getHabitaciones()) if (habitacionId.equals(candidata.getId())) habitacion = candidata;
                                if (!hotelId.equals(hotel.getId()) || habitacion == null || !habitacion.getFotos().contains(confirmacion.url)) {
                                    callback.onError("La fotografía ya no aparece en esta habitación. Actualiza la galería antes de continuar."); return;
                                }
                                confirmacion.cache.delete();
                                try {
                                    contexto.getContentResolver().releasePersistableUriPermission(
                                            imagen, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                } catch (RuntimeException sinPermisoPersistido) { /* El acceso temporal termina con Android. */ }
                                callback.onExito(habitacion);
                            }
                            @Override public void onError(@NonNull String mensaje) {
                                callback.onError(vigente(uid, hotelId)
                                        ? "La foto se guardó en el servidor, pero no pudimos actualizar la galería. Reintenta para confirmarla." : SESION);
                            }
                        });
                    }
                    @Override public void onError(@NonNull String mensaje) { callback.onError(vigente(uid, hotelId) ? mensaje : SESION); }
                });
            });
        } catch (RuntimeException fallo) { callback.onError("No pudimos iniciar la subida. Revisa tu sesión y vuelve a intentarlo."); }
    }

    private File archivoPendiente(String uid, String hotelId, String habitacionId, String solicitud, Uri imagen) throws Exception {
        File directorio = new File(contexto.getCacheDir(), "fotos-habitacion-pendientes");
        if (!directorio.isDirectory() && !directorio.mkdirs()) throw new IllegalArgumentException("No hay espacio para preparar la fotografía.");
        String clave = uid + "\0" + hotelId + "\0" + habitacionId + "\0" + solicitud + "\0" + imagen;
        byte[] resumen = MessageDigest.getInstance("SHA-256").digest(clave.getBytes(StandardCharsets.UTF_8));
        StringBuilder nombre = new StringBuilder();
        for (byte valor : resumen) nombre.append(String.format(java.util.Locale.ROOT, "%02x", valor & 255));
        return new File(directorio, nombre + ".jpg");
    }

    private synchronized byte[] preparar(File cache, Uri uri) throws Exception {
        File[] antiguos = cache.getParentFile().listFiles();
        if (antiguos != null) for (File archivo : antiguos) {
            if (archivo.getName().matches("[a-f0-9]{64}\\.jpg") && !archivo.equals(cache)
                    && archivo.lastModified() < System.currentTimeMillis() - 86400000L) archivo.delete();
        }
        if (cache.isFile() && cache.length() > 0 && cache.length() <= 5L * 1024 * 1024) return Files.readAllBytes(cache.toPath());
        byte[] bytes = PreparadorImagenHotel.preparar(contexto, uri);
        File temporal = File.createTempFile("foto-", ".tmp", cache.getParentFile());
        try {
            Files.write(temporal.toPath(), bytes);
            Files.move(temporal.toPath(), cache.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally { temporal.delete(); }
        return bytes;
    }

    private static boolean vigente(String uid, String hotelId) {
        FirebaseUser actual = FirebaseAuth.getInstance().getCurrentUser();
        return uid != null && actual != null && uid.equals(actual.getUid()) && uid.equals(SessionManager.getUsuarioId())
                && SessionManager.getRolActivo() == Role.ADMIN_HOTEL && hotelId != null && hotelId.equals(SessionManager.getHotelAdministrado());
    }
    private static final class Confirmacion {
        final File cache; final String url;
        Confirmacion(File cache, String url) { this.cache = cache; this.url = url; }
    }
}
