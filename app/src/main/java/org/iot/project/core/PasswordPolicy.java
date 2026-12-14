package org.iot.project.core;

import java.util.regex.Pattern;

/**
 * Política única de contraseñas de la aplicación.
 *
 * <p>Se aplica en el registro de clientes, en el alta de administradores y en
 * el registro de taxistas. Firebase y el backend repiten la misma regla para
 * que una cuenta no pueda crearse con una contraseña más débil desde otro
 * camino. No se aplica al inicio de sesión: una cuenta antigua debe poder
 * entrar y cambiar su contraseña.
 */
public final class PasswordPolicy {

    public static final int MIN = 8;
    public static final int MAX = 128;

    private static final Pattern FUERTE = Pattern.compile(
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{" + MIN + "," + MAX + "}$");

    private PasswordPolicy() {
    }

    /** true si cumple longitud, mayúscula, minúscula y al menos un número. */
    public static boolean valida(String contrasena) {
        return contrasena != null && FUERTE.matcher(contrasena).matches();
    }

    /** Mensaje común para que la UI no invente reglas distintas. */
    public static String requisitos() {
        return "Usa al menos 8 caracteres, con una mayúscula, una minúscula y un número.";
    }
}
