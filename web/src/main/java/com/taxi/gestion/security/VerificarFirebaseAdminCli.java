package com.taxi.gestion.security;

import com.google.firebase.auth.FirebaseAuthException;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.function.Function;

/** Diagnostico de solo lectura: no arranca Spring, MySQL ni el servidor HTTP. */
public final class VerificarFirebaseAdminCli {

    private VerificarFirebaseAdminCli() { }

    public static void main(String[] args) {
        int codigo = args.length == 0
                ? verificar(System.getenv(), TokensFirebaseAdmin::new) : 2;
        System.out.println(mensaje(codigo));
        System.exit(codigo);
    }

    static int verificar(Map<String, String> entorno,
                         Function<String, TokensFirebaseAdmin> crearAdaptador) {
        String proyecto = valor(entorno, "FIREBASE_PROJECT_ID");
        String archivo = valor(entorno, "GOOGLE_APPLICATION_CREDENTIALS");
        var uids = new LinkedHashSet<>(Arrays.asList(
                valor(entorno, "FIREBASE_SUPERADMIN_UIDS").split(",", -1)));
        uids = uids.stream().map(String::trim).collect(
                java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        if (proyecto.isEmpty() || archivo.isEmpty() || uids.isEmpty()
                || uids.stream().anyMatch(uid -> uid.isEmpty() || uid.length() > 128)) return 2;
        try {
            if (!Path.of(archivo).isAbsolute()) return 2;
        } catch (RuntimeException fallo) {
            return 2;
        }
        TokensFirebaseAdmin adaptador = null;
        int resultado = 5;
        try {
            adaptador = crearAdaptador.apply(archivo);
            var auth = adaptador.autenticador(proyecto);
            resultado = 0;
            for (String uid : uids) {
                if (auth.getUser(uid).isDisabled()) {
                    resultado = 4;
                    break;
                }
            }
        } catch (IOException | IllegalArgumentException fallo) {
            resultado = 2;
        } catch (FirebaseAuthException fallo) {
            String codigoAuth = fallo.getAuthErrorCode() == null ? ""
                    : fallo.getAuthErrorCode().name();
            String codigo = fallo.getErrorCode() == null ? "" : fallo.getErrorCode().name();
            if ("USER_NOT_FOUND".equals(codigoAuth) || "USER_DISABLED".equals(codigoAuth)) {
                resultado = 4;
            } else if ("INSUFFICIENT_PERMISSION".equals(codigoAuth)
                    || "INVALID_CREDENTIAL".equals(codigoAuth)
                    || "PERMISSION_DENIED".equals(codigo) || "UNAUTHENTICATED".equals(codigo)) {
                resultado = 3;
            } else {
                resultado = 5;
            }
        } catch (RuntimeException fallo) {
            resultado = 5;
        } finally {
            if (adaptador != null) {
                try {
                    adaptador.cerrar();
                } catch (RuntimeException fallo) {
                    resultado = 5;
                }
            }
        }
        return resultado;
    }

    private static String valor(Map<String, String> entorno, String clave) {
        String valor = entorno.get(clave);
        return valor == null ? "" : valor.trim();
    }

    static String mensaje(int codigo) {
        return switch (codigo) {
            case 0 -> "Firebase Admin: credencial e IAM verificados; cuentas autorizadas activas.";
            case 2 -> "Firebase Admin: configuracion incompleta o invalida.";
            case 3 -> "Firebase Admin: credencial o permisos de Authentication invalidos.";
            case 4 -> "Firebase Admin: un UID autorizado no existe o esta deshabilitado.";
            default -> "Firebase Admin: no fue posible consultar Authentication.";
        };
    }
}
