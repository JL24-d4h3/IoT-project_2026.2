package org.iot.project.utils;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Búsqueda local por palabras, independiente de acentos y mayúsculas. */
public final class BusquedaTexto {
    private static final Pattern ACENTOS = Pattern.compile("\\p{M}+");
    // Android rechaza UNICODE_CHARACTER_CLASS. Esta clase explícita conserva los espacios Unicode.
    private static final Pattern ESPACIOS = Pattern.compile("[\\p{Z}\\s\\x85]+");

    private BusquedaTexto() { }

    public static String normalizar(String texto) {
        if (texto == null) return "";
        String descompuesto = Normalizer.normalize(texto, Normalizer.Form.NFD);
        return ESPACIOS.matcher(ACENTOS.matcher(descompuesto).replaceAll("")
                .toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    public static boolean coincide(String consulta, String... campos) {
        String buscado = normalizar(consulta);
        if (buscado.isEmpty()) return true;
        StringBuilder datos = new StringBuilder();
        if (campos != null) for (String campo : campos) datos.append(' ').append(normalizar(campo));
        String contenido = datos.toString();
        for (String palabra : buscado.split(" ")) if (!contenido.contains(palabra)) return false;
        return true;
    }
}
