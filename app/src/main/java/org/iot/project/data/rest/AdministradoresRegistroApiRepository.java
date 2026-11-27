package org.iot.project.data.rest;

import androidx.annotation.NonNull;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.gson.JsonObject;
import org.iot.project.core.ResultCallback;
import org.iot.project.core.SessionManager;
import org.iot.project.data.repository.AdministradoresRegistroRepository;
import org.iot.project.models.NuevoAdministrador;
import org.iot.project.models.Role;
import org.iot.project.models.User;

import java.util.Locale;

/** Alta privilegiada en el servidor: no cambia la sesión Firebase del teléfono. */
public final class AdministradoresRegistroApiRepository implements AdministradoresRegistroRepository {
    private static final String SESION = "Inicia sesión como superadministrador para registrar administradores.";

    @Override public void registrar(String solicitudId, NuevoAdministrador datos, ResultCallback<User> callback) {
        final FirebaseUser usuario = FirebaseAuth.getInstance().getCurrentUser();
        final String uid = usuario == null ? null : usuario.getUid();
        if (!vigente(uid)) { callback.onError(SESION); return; }
        try {
            usuario.getIdToken(false).addOnCompleteListener(resultado -> {
                if (!vigente(uid)) { callback.onError(SESION); return; }
                String token = resultado.isSuccessful() && resultado.getResult() != null
                        ? resultado.getResult().getToken() : null;
                if (token == null || token.isBlank() || token.length() > 16384
                        || token.contains("\r") || token.contains("\n")) {
                    callback.onError("No pudimos verificar tu sesión. Revisa la conexión e inténtalo de nuevo.");
                    return;
                }
                TaxistasApi.ejecutar(() -> {
                    if (!vigente(uid)) throw new IllegalArgumentException(SESION);
                    JsonObject cuerpo = new JsonObject();
                    cuerpo.addProperty("solicitudId", solicitudId);
                    cuerpo.addProperty("nombres", datos.nombres);
                    cuerpo.addProperty("apellidos", datos.apellidos);
                    cuerpo.addProperty("email", datos.email);
                    cuerpo.addProperty("telefono", datos.telefono);
                    cuerpo.addProperty("contrasena", datos.getContrasena());
                    JsonObject respuesta = TaxistasApi.getInstancia().objeto("POST",
                            "/api/admin/administradores-hoteles", cuerpo, token);
                    if (!vigente(uid)) throw new IllegalArgumentException(SESION);
                    return confirmar(respuesta, solicitudId, datos);
                }, new ResultCallback<User>() {
                    @Override public void onExito(@NonNull User creado) {
                        if (vigente(uid)) callback.onExito(creado); else callback.onError(SESION);
                    }
                    @Override public void onError(@NonNull String mensaje) {
                        callback.onError(vigente(uid) ? mensaje : SESION);
                    }
                });
            });
        } catch (RuntimeException fallo) {
            callback.onError(vigente(uid) ? "No pudimos verificar tu sesión. Inténtalo de nuevo." : SESION);
        }
    }

    static User confirmar(JsonObject respuesta, String solicitudId, NuevoAdministrador datos) {
        String esperado = "adminhotel_" + solicitudId.replace("-", "").toLowerCase(Locale.ROOT);
        if (respuesta == null || !esperado.equals(texto(respuesta, "id"))
                || !"ADMIN_HOTEL".equals(texto(respuesta, "rol"))
                || !datos.email.equals(texto(respuesta, "email"))
                || !datos.nombres.equals(texto(respuesta, "nombres"))
                || !datos.apellidos.equals(texto(respuesta, "apellidos"))
                || !datos.telefono.equals(texto(respuesta, "telefono"))
                || !respuesta.has("activo") || !respuesta.get("activo").isJsonPrimitive()
                || !respuesta.getAsJsonPrimitive("activo").isBoolean()) {
            throw new IllegalArgumentException("El servidor no confirmó el registro. Reintenta con los mismos datos para comprobarlo.");
        }
        User creado = new User(esperado, datos.nombres, datos.apellidos, Role.ADMIN_HOTEL);
        creado.setEmail(datos.email);
        creado.setTelefono(texto(respuesta, "telefono"));
        creado.setActivo(respuesta.get("activo").getAsBoolean());
        return creado;
    }

    private static String texto(JsonObject objeto, String clave) {
        return objeto.has(clave) && objeto.get(clave).isJsonPrimitive()
                && objeto.getAsJsonPrimitive(clave).isString() ? objeto.get(clave).getAsString() : "";
    }

    private static boolean vigente(String uid) {
        FirebaseUser actual = FirebaseAuth.getInstance().getCurrentUser();
        return uid != null && actual != null && uid.equals(actual.getUid())
                && uid.equals(SessionManager.getIdentidadId()) && SessionManager.getRolActivo() == Role.SUPERADMIN;
    }
}
