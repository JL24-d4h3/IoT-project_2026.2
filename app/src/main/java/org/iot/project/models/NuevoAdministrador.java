package org.iot.project.models;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** Datos transitorios del alta. La contraseña no se guarda en preferencias ni en Firestore. */
public final class NuevoAdministrador {
    public final String nombres, apellidos, email, telefono;
    private final String contrasena;

    public NuevoAdministrador(String nombres, String apellidos, String email, String telefono,
                              String contrasena, String confirmacion) {
        this.nombres = nombre(nombres, "Escribe los nombres.");
        this.apellidos = nombre(apellidos, "Escribe los apellidos.");
        this.email = limpio(email).toLowerCase(Locale.ROOT);
        this.telefono = limpio(telefono);
        if (this.email.length() > 254 || !this.email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
            throw new IllegalArgumentException("Escribe un correo válido.");
        if (this.telefono.length() > 30)
            throw new IllegalArgumentException("El teléfono debe tener como máximo 30 caracteres.");
        if (contrasena == null || contrasena.isBlank() || contrasena.length() < 8 || contrasena.length() > 128)
            throw new IllegalArgumentException("La contraseña debe tener entre 8 y 128 caracteres.");
        if (!contrasena.equals(confirmacion))
            throw new IllegalArgumentException("Las contraseñas no coinciden.");
        this.contrasena = contrasena;
    }

    public String getContrasena() { return contrasena; }

    /** Solo en memoria: permite reconocer el mismo envío sin conservar su contraseña en el ViewModel. */
    public String firma() {
        try {
            MessageDigest resumen = MessageDigest.getInstance("SHA-256");
            for (String campo : new String[]{nombres, apellidos, email, telefono, contrasena}) {
                byte[] contenido = campo.getBytes(StandardCharsets.UTF_8);
                resumen.update(java.nio.ByteBuffer.allocate(4).putInt(contenido.length).array());
                resumen.update(contenido);
            }
            byte[] bytes = resumen.digest();
            StringBuilder firma = new StringBuilder();
            for (byte valor : bytes) firma.append(String.format(Locale.ROOT, "%02x", valor & 255));
            return firma.toString();
        } catch (NoSuchAlgorithmException imposible) { throw new IllegalStateException(imposible); }
    }

    private static String nombre(String valor, String mensaje) {
        String nombre = limpio(valor);
        if (nombre.isEmpty()) throw new IllegalArgumentException(mensaje);
        if (nombre.length() > 100) throw new IllegalArgumentException("Los nombres y apellidos admiten hasta 100 caracteres.");
        return nombre;
    }
    private static String limpio(String valor) { return valor == null ? "" : valor.trim(); }
}
