package org.iot.project.data.firebase;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.exceptions.ClearCredentialException;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.auth.UserInfo;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;

import org.iot.project.core.ResultCallback;
import org.iot.project.data.repository.AccesoRepository;
import org.iot.project.data.repository.FotosClienteRepository;
import org.iot.project.data.rest.FotosClienteApiRepository;
import org.iot.project.models.Cuenta;
import org.iot.project.models.Role;
import org.iot.project.models.User;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Credenciales en Auth y perfil/rol en usuarios/{uid}; nunca consulta mocks. */
public final class FirebaseAccesoRepository implements AccesoRepository {

    private final FotosClienteRepository fotosCliente;
    public FirebaseAccesoRepository() { this.fotosCliente = null; }
    /** Permite verificar Auth/Firestore locales sin subir fotografías reales. */
    public FirebaseAccesoRepository(FotosClienteRepository fotosCliente) {
        this.fotosCliente = java.util.Objects.requireNonNull(fotosCliente);
    }

    // Los callbacks de una operacion anterior no pueden restaurar otra sesion.
    private volatile int operacion;
    private volatile boolean autenticando;

    @Override
    public void iniciarSesion(@NonNull String email, @NonNull String contrasena,
                              @NonNull ResultCallback<Cuenta> callback) {
        String correo = normalizar(email);
        if (correo.isEmpty() || contrasena.isEmpty()) {
            callback.onError("Escribe tu correo y contraseña para continuar.");
            return;
        }
        int solicitud = comenzar(callback);
        if (solicitud < 0) {
            return;
        }
        auth().setLanguageCode("es");
        auth().signInWithEmailAndPassword(correo, contrasena)
                .addOnSuccessListener(resultado -> {
                    FirebaseUser usuario = resultado.getUser();
                    if (comprobar(solicitud, usuario, callback)) {
                        cargarPerfil(solicitud, usuario, callback);
                    }
                })
                .addOnFailureListener(error -> fallar(solicitud, error, callback));
    }

    @Override
    public void iniciarSesionGoogle(@NonNull String idToken, @NonNull ResultCallback<Cuenta> callback) {
        try {
            exigirTokenGoogle(idToken);
        } catch (IllegalArgumentException error) {
            callback.onError(error.getMessage());
            return;
        }
        int solicitud = comenzar(callback);
        if (solicitud < 0) return;
        try {
            auth().setLanguageCode("es");
            auth().signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                    .addOnSuccessListener(resultado -> {
                        FirebaseUser usuario = resultado.getUser();
                        if (comprobar(solicitud, usuario, callback)) {
                            cargarPerfil(solicitud, usuario, callback, true);
                        }
                    })
                    .addOnFailureListener(error -> fallarGoogle(solicitud, error, callback));
        } catch (RuntimeException error) {
            fallarGoogle(solicitud, error, callback);
        }
    }

    @Override
    public void registrar(@NonNull User borrador, @NonNull String contrasena,
                          @NonNull ResultCallback<Cuenta> callback) {
        final Map<String, Object> perfil;
        String correo = normalizar(borrador.getEmail());
        try {
            if (correo.isEmpty() || !org.iot.project.core.PasswordPolicy.valida(contrasena)) {
                throw new IllegalArgumentException(org.iot.project.core.PasswordPolicy.requisitos());
            }
            perfil = PerfilFirebase.nuevoCliente(borrador, correo);
        } catch (IllegalArgumentException error) {
            callback.onError(FirebaseErrores.mensaje(error));
            return;
        }
        int solicitud = comenzar(callback);
        if (solicitud < 0) {
            return;
        }
        auth().setLanguageCode("es");
        auth().createUserWithEmailAndPassword(correo, contrasena)
                .addOnSuccessListener(resultado -> {
                    FirebaseUser usuario = resultado.getUser();
                    if (!comprobar(solicitud, usuario, callback)) {
                        return;
                    }
                    perfil.put("email", usuario.getEmail());
                    perfil.put("creadoEn", FieldValue.serverTimestamp());
                    perfil.put("actualizadoEn", FieldValue.serverTimestamp());
                    db().collection("usuarios").document(usuario.getUid()).set(perfil)
                            .addOnSuccessListener(ignorado -> {
                                if (!comprobar(solicitud, usuario, callback)) {
                                    return;
                                }
                                Cuenta cuenta = PerfilFirebase.cuenta(usuario.getUid(), usuario.getEmail(), perfil);
                                // La pantalla confirma el alta y vuelve al formulario de acceso.
                                autenticando = false;
                                cerrarSesion();
                                callback.onExito(cuenta);
                            })
                            .addOnFailureListener(error -> {
                                if (!comprobar(solicitud, usuario, callback)) {
                                    return;
                                }
                                autenticando = false;
                                cerrarSesion();
                                callback.onError("La cuenta se creó, pero no pudimos guardar su perfil. "
                                        + "Intenta iniciar sesión para completar la configuración. "
                                        + FirebaseErrores.mensaje(error));
                            });
                })
                .addOnFailureListener(error -> fallar(solicitud, error, callback));
    }

    @Override
    public void registrarConFoto(@NonNull User borrador, @NonNull String contrasena,
                                 @NonNull Uri foto, @NonNull String solicitudId,
                                 @NonNull ResultCallback<Cuenta> callback) {
        final Map<String, Object> perfil;
        String correo = normalizar(borrador.getEmail());
        try {
            if (!org.iot.project.core.PasswordPolicy.valida(contrasena) || foto == null
                    || !"content".equals(foto.getScheme())
                    || foto.getAuthority() == null || solicitudId == null
                    || !UUID.fromString(solicitudId).toString().equals(solicitudId)) {
                throw new IllegalArgumentException(org.iot.project.core.PasswordPolicy.requisitos()
                        + " Selecciona además tu fotografía.");
            }
            perfil = PerfilFirebase.nuevoClienteRegistro(borrador, correo, solicitudId);
        } catch (IllegalArgumentException error) {
            callback.onError(FirebaseErrores.mensaje(error)); return;
        }
        int solicitud = comenzar(callback);
        if (solicitud < 0) return;
        try {
            auth().setLanguageCode("es");
            auth().createUserWithEmailAndPassword(correo, contrasena).addOnSuccessListener(resultado -> {
                FirebaseUser usuario = resultado.getUser();
                if (comprobar(solicitud, usuario, callback)) prepararPerfilRegistro(solicitud, usuario, perfil, foto, solicitudId, callback);
            }).addOnFailureListener(error -> {
                if (solicitud != operacion) { cancelar(callback); return; }
                if (!(error instanceof FirebaseAuthUserCollisionException)) { fallar(solicitud, error, callback); return; }
                // La contraseña prueba la propiedad del UID. Sólo se retoman perfiles pendientes.
                auth().signInWithEmailAndPassword(correo, contrasena).addOnSuccessListener(resultado -> {
                    FirebaseUser usuario = resultado.getUser();
                    if (comprobar(solicitud, usuario, callback)) prepararPerfilRegistro(solicitud, usuario, perfil, foto, solicitudId, callback);
                }).addOnFailureListener(fallo -> terminarConError(solicitud,
                        "No pudimos retomar el registro. Comprueba la contraseña o inicia sesión si tu cuenta ya estaba completa.", callback));
            });
        } catch (RuntimeException error) { fallar(solicitud, error, callback); }
    }

    private void prepararPerfilRegistro(int solicitud, FirebaseUser usuario, Map<String, Object> perfil,
                                       Uri foto, String solicitudId, ResultCallback<Cuenta> callback) {
        DocumentReference referencia = db().collection("usuarios").document(usuario.getUid());
        db().runTransaction(transaccion -> {
            exigirVigencia(solicitud, usuario);
            var existente = transaccion.get(referencia);
            Map<String, Object> anterior = existente.getData();
            if (existente.exists()) {
                if (!"CLIENTE".equals(anterior.get("rol")) || !Boolean.TRUE.equals(anterior.get("activo"))) {
                    throw new IllegalArgumentException("Esta cuenta ya está registrada. Inicia sesión con su acceso habitual.");
                }
                if (!Boolean.FALSE.equals(anterior.get("registroCompleto"))) {
                    // Sólo confirma el mismo envío cuya respuesta pudo perderse; no edita el perfil completo.
                    if (Boolean.TRUE.equals(anterior.get("registroCompleto"))
                            && solicitudId.equals(anterior.get("solicitudRegistroFoto"))) return false;
                    throw new IllegalArgumentException("Esta cuenta ya está registrada. Inicia sesión para continuar.");
                }
            }
            Map<String, Object> datos = new HashMap<>(perfil);
            datos.put("email", usuario.getEmail());
            datos.put("actualizadoEn", FieldValue.serverTimestamp());
            if (!existente.exists()) datos.put("creadoEn", FieldValue.serverTimestamp());
            exigirVigencia(solicitud, usuario);
            if (existente.exists()) transaccion.update(referencia, datos);
            else transaccion.set(referencia, datos);
            return true;
        }).addOnSuccessListener(necesitaFoto -> {
            if (!comprobar(solicitud, usuario, callback)) return;
            if (!necesitaFoto) {
                confirmarRegistro(solicitud, usuario, solicitudId, null, callback);
                return;
            }
            FotosClienteRepository fotos = fotosCliente != null ? fotosCliente
                    : new FotosClienteApiRepository(FirebaseApp.getInstance().getApplicationContext());
            try {
                fotos.subir(usuario.getUid(), solicitudId, foto, new ResultCallback<String>() {
                    @Override public void onExito(@NonNull String url) {
                        confirmarRegistro(solicitud, usuario, solicitudId, url, callback);
                    }
                    @Override public void onError(@NonNull String mensaje) {
                        terminarConError(solicitud, "Tu cuenta se guardó, pero la fotografía está pendiente de confirmar. "
                                + "Reintenta con el mismo correo y contraseña. " + mensaje, callback);
                    }
                });
            } catch (RuntimeException error) { falloRegistroPendiente(solicitud, error, callback); }
        }).addOnFailureListener(error -> falloRegistroPendiente(solicitud, error, callback));
    }

    private void confirmarRegistro(int solicitud, FirebaseUser usuario, String solicitudId, String url,
                                   ResultCallback<Cuenta> callback) {
        if (!comprobar(solicitud, usuario, callback)) return;
        db().collection("usuarios").document(usuario.getUid()).get(Source.SERVER).addOnSuccessListener(documento -> {
            if (!comprobar(solicitud, usuario, callback)) return;
            try {
                Map<String, Object> datos = documento.getData();
                Object foto = datos == null ? null : datos.get("fotoUrl");
                if (datos == null || !Boolean.TRUE.equals(datos.get("registroCompleto"))
                        || !solicitudId.equals(datos.get("solicitudRegistroFoto")) || !(foto instanceof String)
                        || (url != null && !url.equals(foto))) throw new IllegalArgumentException(
                                "No pudimos confirmar la foto del perfil. Reintenta el registro.");
                java.net.URI uri = java.net.URI.create((String) foto);
                if (!"https".equalsIgnoreCase(uri.getScheme()) || !"res.cloudinary.com".equalsIgnoreCase(uri.getHost())
                        || uri.getUserInfo() != null || uri.getFragment() != null) throw new IllegalArgumentException(
                                "El servidor no confirmó una fotografía válida. Reintenta el registro.");
                Cuenta cuenta = PerfilFirebase.cuenta(usuario.getUid(), usuario.getEmail(), datos);
                if (cuenta.getRol() != Role.CLIENTE) throw new IllegalArgumentException("El perfil de registro no es válido.");
                autenticando = false;
                cerrarSesion();
                callback.onExito(cuenta);
            } catch (IllegalArgumentException error) { fallar(solicitud, error, callback); }
        }).addOnFailureListener(error -> falloRegistroPendiente(solicitud, error, callback));
    }

    private void falloRegistroPendiente(int solicitud, Exception error, ResultCallback<Cuenta> callback) {
        Throwable causa = error;
        for (int nivel = 0; causa != null && nivel < 10; nivel++, causa = causa.getCause()) {
            if (causa instanceof IllegalArgumentException && causa.getMessage() != null) {
                terminarConError(solicitud, causa.getMessage(), callback);
                return;
            }
        }
        terminarConError(solicitud, "No pudimos completar el registro. Reintenta con el mismo correo y contraseña. "
                + FirebaseErrores.mensaje(error), callback);
    }

    @Override
    public void restaurarSesion(@NonNull ResultCallback<Cuenta> callback) {
        FirebaseUser usuario = auth().getCurrentUser();
        if (usuario == null) {
            callback.onError("Inicia sesión para continuar.");
            return;
        }
        int solicitud = comenzar(callback);
        if (solicitud < 0) {
            return;
        }
        // reload detecta cuentas deshabilitadas o eliminadas en Authentication.
        usuario.reload().addOnSuccessListener(ignorado -> {
            if (comprobar(solicitud, usuario, callback)) {
                cargarPerfil(solicitud, usuario, callback);
            }
        }).addOnFailureListener(error -> fallar(solicitud, error, callback));
    }

    @Override
    public void recuperarContrasena(@NonNull String email,
                                   @NonNull ResultCallback<String> callback) {
        String correo = normalizar(email);
        if (correo.isEmpty()) {
            callback.onError("Escribe tu correo.");
            return;
        }
        auth().setLanguageCode("es");
        auth().sendPasswordResetEmail(correo)
                .addOnSuccessListener(ignorado -> callback.onExito(correo))
                .addOnFailureListener(error -> {
                    // Mismo resultado cuando la cuenta no existe: evita enumerar correos.
                    if (error instanceof FirebaseAuthException
                            && "ERROR_USER_NOT_FOUND".equals(((FirebaseAuthException) error).getErrorCode())) {
                        callback.onExito(correo);
                    } else {
                        callback.onError(FirebaseErrores.mensaje(error));
                    }
                });
    }

    @Override
    public void cerrarSesion() {
        operacion++;
        autenticando = false;
        limpiarEstadoGoogle();
        auth().signOut();
    }

    private static void limpiarEstadoGoogle() {
        FirebaseUser usuario = auth().getCurrentUser();
        if (usuario == null) return;
        boolean google = false;
        for (UserInfo proveedor : usuario.getProviderData()) {
            if (GoogleAuthProvider.PROVIDER_ID.equals(proveedor.getProviderId())) {
                google = true;
                break;
            }
        }
        if (!google) return;
        try {
            Context app = FirebaseApp.getInstance().getApplicationContext();
            CredentialManager.create(app).clearCredentialStateAsync(new ClearCredentialStateRequest(),
                    null, ContextCompat.getMainExecutor(app),
                    new CredentialManagerCallback<Void, ClearCredentialException>() {
                        @Override public void onResult(Void resultado) { }
                        @Override public void onError(@NonNull ClearCredentialException error) { }
                    });
        } catch (RuntimeException ignorado) {
            // El cierre de Firebase no depende de que esté disponible el proveedor del dispositivo.
        }
    }

    private void cargarPerfil(int solicitud, FirebaseUser usuario, ResultCallback<Cuenta> callback) {
        cargarPerfil(solicitud, usuario, callback, false);
    }

    private void cargarPerfil(int solicitud, FirebaseUser usuario, ResultCallback<Cuenta> callback,
                              boolean accesoGoogle) {
        DocumentReference referencia = db().collection("usuarios").document(usuario.getUid());
        referencia.get(Source.SERVER).addOnSuccessListener(documento -> {
            if (!comprobar(solicitud, usuario, callback)) {
                return;
            }
            if (documento.exists()) {
                entregarPerfil(solicitud, usuario, documento.getData(), callback, accesoGoogle);
                return;
            }
            // Usuarios creados previamente en Auth estrenan perfil CLIENTE.
            // Los privilegios se provisionan en consola/backend, nunca por correo en la app.
            Map<String, Object> inicial = perfilInicial(usuario);
            db().runTransaction(transaccion -> {
                exigirVigencia(solicitud, usuario);
                com.google.firebase.firestore.DocumentSnapshot actual = transaccion.get(referencia);
                exigirVigencia(solicitud, usuario);
                if (actual.exists()) {
                    return actual.getData();
                }
                exigirVigencia(solicitud, usuario);
                transaccion.set(referencia, inicial);
                return inicial;
            }).addOnSuccessListener(datos -> entregarPerfil(solicitud, usuario, datos, callback, accesoGoogle))
                    .addOnFailureListener(error -> fallar(solicitud, error, callback));
        }).addOnFailureListener(error -> fallar(solicitud, error, callback));
    }

    private void entregarPerfil(int solicitud, FirebaseUser usuario, Map<String, Object> datos,
                               ResultCallback<Cuenta> callback, boolean accesoGoogle) {
        if (!comprobar(solicitud, usuario, callback)) {
            return;
        }
        final Cuenta cuenta;
        try {
            cuenta = PerfilFirebase.cuenta(usuario.getUid(), usuario.getEmail(), datos);
            if (accesoGoogle && cuenta.getRol() == Role.CONDUCTOR) {
                throw new IllegalArgumentException("Usa la opción Taxista con tu cuenta del sistema web.");
            }
        } catch (IllegalArgumentException error) {
            fallar(solicitud, error, callback);
            return;
        }
        autenticando = false;
        callback.onExito(cuenta);
    }

    private void fallar(int solicitud, Exception error, ResultCallback<Cuenta> callback) {
        terminarConError(solicitud, FirebaseErrores.mensaje(error), callback);
    }

    private void fallarGoogle(int solicitud, Exception error, ResultCallback<Cuenta> callback) {
        terminarConError(solicitud, FirebaseErrores.mensajeGoogle(error), callback);
    }

    private void terminarConError(int solicitud, String mensaje, ResultCallback<Cuenta> callback) {
        if (solicitud != operacion) {
            cancelar(callback);
            return;
        }
        autenticando = false;
        try {
            cerrarSesion();
        } catch (RuntimeException ignorado) {
            // La limpieza del SDK tampoco debe dejar el formulario indefinidamente en carga.
        }
        callback.onError(mensaje);
    }

    private int comenzar(ResultCallback<Cuenta> callback) {
        if (autenticando) {
            callback.onError("Espera a que termine la solicitud de acceso anterior.");
            return -1;
        }
        autenticando = true;
        return ++operacion;
    }

    private boolean comprobar(int solicitud, FirebaseUser usuario, ResultCallback<Cuenta> callback) {
        if (solicitud != operacion) {
            cancelar(callback);
            return false;
        }
        FirebaseUser actual = auth().getCurrentUser();
        if (usuario == null || actual == null || !actual.getUid().equals(usuario.getUid())) {
            // Una sesión diferente no pertenece a esta respuesta y no debe cerrarse.
            operacion++;
            autenticando = false;
            callback.onError("La sesión cambió. Inicia sesión de nuevo.");
            return false;
        }
        return true;
    }

    private void cancelar(ResultCallback<Cuenta> callback) {
        // Una respuesta vieja no cambia el bloqueo ni las credenciales de una operación nueva.
        callback.onError("La solicitud fue cancelada. Inténtalo de nuevo.");
    }

    private void exigirVigencia(int solicitud, FirebaseUser usuario) {
        FirebaseUser actual = auth().getCurrentUser();
        if (solicitud != operacion || actual == null || !usuario.getUid().equals(actual.getUid())) {
            throw new IllegalArgumentException("La sesión cambió. Inicia sesión de nuevo.");
        }
    }

    /** Validación de transporte; Firebase sigue verificando firma, emisor y vigencia. */
    static void exigirTokenGoogle(String idToken) {
        if (idToken == null || idToken.length() > 16384
                || !idToken.matches("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("No se recibió una credencial válida de Google. Inténtalo de nuevo.");
        }
    }

    private static Map<String, Object> perfilInicial(FirebaseUser usuario) {
        Map<String, Object> datos = datosPerfilInicial(usuario.getDisplayName(), usuario.getEmail(),
                usuario.getPhotoUrl() == null ? null : usuario.getPhotoUrl().toString());
        datos.put("creadoEn", FieldValue.serverTimestamp());
        datos.put("actualizadoEn", FieldValue.serverTimestamp());
        return datos;
    }

    static Map<String, Object> datosPerfilInicial(String nombre, String correo, String foto) {
        Map<String, Object> datos = new HashMap<>();
        String email = correo == null ? "" : correo.trim();
        if (nombre == null || nombre.trim().isEmpty()) {
            nombre = email.contains("@") ? email.substring(0, email.indexOf('@')) : "Usuario";
        }
        datos.put("nombres", nombre.trim());
        datos.put("apellidos", "");
        datos.put("email", email);
        datos.put("telefono", "");
        datos.put("direccion", "");
        datos.put("fotoUrl", foto == null ? "" : foto.trim());
        datos.put("rol", Role.CLIENTE.name());
        datos.put("activo", true);
        return datos;
    }

    private static String normalizar(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static FirebaseAuth auth() {
        return FirebaseAuth.getInstance();
    }

    private static FirebaseFirestore db() {
        return FirebaseFirestore.getInstance();
    }
}
