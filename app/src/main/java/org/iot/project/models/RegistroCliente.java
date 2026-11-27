package org.iot.project.models;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Datos obligatorios del registro manual. La fotografía se valida al seleccionarla. */
public final class RegistroCliente {
    public static final List<String> TIPOS_DOCUMENTO = Collections.unmodifiableList(
            Arrays.asList("DNI", "PASAPORTE", "CARNET_EXTRANJERIA"));
    public enum Campo { NOMBRES, APELLIDOS, TIPO_DOCUMENTO, NUMERO_DOCUMENTO,
        FECHA_NACIMIENTO, CORREO, TELEFONO, DOMICILIO }
    private RegistroCliente() { }

    public static void validar(User datos) { validar(datos, LocalDate.now()); }

    public static void validar(User datos, LocalDate hoy) {
        if (datos == null) throw new Validacion(Campo.NOMBRES, "Completa tus datos para registrarte.");
        exigirTexto(datos.getNombres(), 100, Campo.NOMBRES, "Escribe tus nombres (hasta 100 caracteres).");
        exigirTexto(datos.getApellidos(), 100, Campo.APELLIDOS, "Escribe tus apellidos (hasta 100 caracteres).");
        if (!TIPOS_DOCUMENTO.contains(datos.getTipoDocumento()))
            throw new Validacion(Campo.TIPO_DOCUMENTO, "Selecciona DNI, pasaporte o carné de extranjería.");
        String documento = limpio(datos.getNumeroDocumento());
        if ("DNI".equals(datos.getTipoDocumento()) ? !documento.matches("[0-9]{8}")
                : !documento.matches("[A-Za-z0-9]{3,30}"))
            throw new Validacion(Campo.NUMERO_DOCUMENTO, "DNI".equals(datos.getTipoDocumento())
                    ? "El DNI debe tener ocho dígitos." : "Escribe de 3 a 30 letras o números para el documento.");
        try {
            LocalDate fecha = LocalDate.parse(limpio(datos.getFechaNacimiento()));
            if (fecha.isBefore(LocalDate.of(1900, 1, 1)) || fecha.isAfter(hoy)) throw new DateTimeParseException("fecha", "", 0);
        } catch (DateTimeParseException error) {
            throw new Validacion(Campo.FECHA_NACIMIENTO, "Selecciona una fecha de nacimiento válida que no sea futura.");
        }
        String correo = limpio(datos.getEmail());
        if (correo.length() > 254 || !correo.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
            throw new Validacion(Campo.CORREO, "Escribe un correo electrónico válido.");
        String telefono = limpio(datos.getTelefono());
        if (telefono.length() > 40 || !telefono.matches("\\+?[0-9\\s().-]+")
                || !telefono.replaceAll("[^0-9]", "").matches("[0-9]{7,15}"))
            throw new Validacion(Campo.TELEFONO, "Escribe un teléfono de 7 a 15 dígitos; puedes incluir el código de país.");
        exigirTexto(datos.getDireccion(), 300, Campo.DOMICILIO, "Escribe tu domicilio (hasta 300 caracteres).");
    }

    private static void exigirTexto(String valor, int maximo, Campo campo, String mensaje) {
        String texto = limpio(valor);
        if (texto.isEmpty() || texto.length() > maximo || texto.indexOf(0) >= 0)
            throw new Validacion(campo, mensaje);
    }
    private static String limpio(String valor) { return valor == null ? "" : valor.trim(); }
    public static final class Validacion extends IllegalArgumentException {
        private final Campo campo;
        public Validacion(Campo campo, String mensaje) { super(mensaje); this.campo = campo; }
        public Campo getCampo() { return campo; }
    }
}
