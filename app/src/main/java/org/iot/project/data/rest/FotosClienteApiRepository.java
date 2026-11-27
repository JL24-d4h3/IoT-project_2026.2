package org.iot.project.data.rest;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import androidx.annotation.NonNull;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import org.iot.project.core.ResultCallback;
import org.iot.project.data.repository.FotosClienteRepository;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.UUID;

/** Foto del propio registro: no requiere una sesión de navegación ya iniciada. */
public final class FotosClienteApiRepository implements FotosClienteRepository {
    private static final String SESION = "La sesión del registro cambió. Vuelve a introducir tu correo y contraseña.";
    private final Context contexto;
    public FotosClienteApiRepository(Context contexto) { this.contexto = contexto.getApplicationContext(); }

    @Override public void subir(String usuarioId, String solicitudId, Uri imagen, ResultCallback<String> callback) {
        FirebaseUser usuario = FirebaseAuth.getInstance().getCurrentUser();
        if (!vigente(usuarioId)) { callback.onError(SESION); return; }
        try {
            if (usuarioId.isBlank() || usuarioId.contains("/") || usuarioId.length() > 128 || imagen == null
                    || !"content".equals(imagen.getScheme()) || imagen.getAuthority() == null
                    || !UUID.fromString(solicitudId).toString().equals(solicitudId)) throw new IllegalArgumentException();
        } catch (RuntimeException invalido) { callback.onError("Selecciona una fotografía válida del dispositivo."); return; }
        try {
            usuario.getIdToken(false).addOnCompleteListener(resultado -> {
                if (!vigente(usuarioId)) { callback.onError(SESION); return; }
                String token = resultado.isSuccessful() && resultado.getResult() != null ? resultado.getResult().getToken() : null;
                if (token == null || token.isBlank() || token.length() > 16384 || token.contains("\r") || token.contains("\n")) {
                    callback.onError("No pudimos verificar tu cuenta para subir la fotografía."); return;
                }
                TaxistasApi.ejecutar(() -> {
                    if (!vigente(usuarioId)) throw new IllegalArgumentException(SESION);
                    File cache;
                    byte[] bytes;
                    try {
                        cache = archivoPendiente(usuarioId, solicitudId, imagen);
                        bytes = preparar(cache, imagen);
                    } catch (IllegalArgumentException invalida) { throw invalida; }
                    catch (Exception fallo) { throw new IllegalArgumentException("No pudimos preparar la foto. Revisa el espacio disponible y vuelve a seleccionarla."); }
                    if (!vigente(usuarioId)) throw new IllegalArgumentException(SESION);
                    String url = FotosClienteJson.confirmar(TaxistasApi.getInstancia().subirFotoHotel(
                            "/api/clientes/me/foto", solicitudId, bytes, token), usuarioId, solicitudId);
                    return new Confirmacion(cache, url);
                }, new ResultCallback<Confirmacion>() {
                    @Override public void onExito(@NonNull Confirmacion confirmacion) {
                        if (!vigente(usuarioId)) { callback.onError(SESION); return; }
                        FirebaseFirestore.getInstance().collection("usuarios").document(usuarioId).get(Source.SERVER)
                                .addOnSuccessListener(perfil -> {
                                    if (!vigente(usuarioId)) { callback.onError(SESION); return; }
                                    if (!perfil.exists() || !"CLIENTE".equals(perfil.get("rol"))
                                            || !Boolean.TRUE.equals(perfil.get("activo"))
                                            || !Boolean.TRUE.equals(perfil.get("registroCompleto"))
                                            || !solicitudId.equals(perfil.get("solicitudRegistroFoto"))
                                            || !confirmacion.url.equals(perfil.get("fotoUrl"))) {
                                        callback.onError("La fotografía todavía no está confirmada en tu perfil. Reintenta el registro."); return;
                                    }
                                    // Conserva el JPEG durante 24 h: otra lectura final del registro
                                    // puede fallar después de que el servidor haya confirmado la foto.
                                    try { contexto.getContentResolver().releasePersistableUriPermission(imagen, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
                                    catch (RuntimeException permisoTemporal) { }
                                    callback.onExito(confirmacion.url);
                                }).addOnFailureListener(fallo -> callback.onError(vigente(usuarioId)
                                        ? "La foto se guardó, pero no pudimos confirmar tu perfil. Reintenta para completar el registro." : SESION));
                    }
                    @Override public void onError(@NonNull String mensaje) { callback.onError(vigente(usuarioId) ? mensaje : SESION); }
                });
            });
        } catch (RuntimeException fallo) { callback.onError("No pudimos iniciar la subida. Reintenta el registro."); }
    }

    private File archivoPendiente(String uid, String solicitud, Uri imagen) throws Exception {
        File directorio = new File(contexto.getCacheDir(), "foto-cliente-pendiente");
        if (!directorio.isDirectory() && !directorio.mkdirs()) throw new IllegalArgumentException("No hay espacio para preparar la fotografía.");
        String clave = uid + "\0" + solicitud + "\0" + imagen;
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
        try { Files.write(temporal.toPath(), bytes); Files.move(temporal.toPath(), cache.toPath(), StandardCopyOption.REPLACE_EXISTING); }
        finally { temporal.delete(); }
        return bytes;
    }
    private static boolean vigente(String uid) {
        FirebaseUser actual = FirebaseAuth.getInstance().getCurrentUser();
        return uid != null && actual != null && uid.equals(actual.getUid());
    }
    private static final class Confirmacion {
        final File cache; final String url;
        Confirmacion(File cache, String url) { this.cache = cache; this.url = url; }
    }
}
