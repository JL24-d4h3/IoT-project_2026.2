package org.iot.project.models;

import java.util.Locale;

/** Punto elegido para el hotel y los datos de dirección que devolvió el buscador. */
public final class UbicacionHotel {
    public final double latitud;
    public final double longitud;
    public final String direccion;
    public final String ciudad;
    public final String distrito;

    public UbicacionHotel(double latitud, double longitud, String direccion,
                          String ciudad, String distrito) {
        if (!coordenadasValidas(latitud, longitud)) {
            throw new IllegalArgumentException("Selecciona una ubicación válida para el hotel.");
        }
        this.latitud = latitud;
        this.longitud = longitud;
        this.direccion = limpio(direccion);
        this.ciudad = limpio(ciudad);
        this.distrito = limpio(distrito);
    }

    public static boolean coordenadasValidas(double latitud, double longitud) {
        return Double.isFinite(latitud) && Double.isFinite(longitud)
                && latitud >= -90d && latitud <= 90d && longitud >= -180d && longitud <= 180d
                && !(latitud == 0d && longitud == 0d);
    }

    public String etiqueta() {
        if (!direccion.isEmpty()) return direccion;
        if (!ciudad.isEmpty() && !distrito.isEmpty() && !ciudad.equalsIgnoreCase(distrito)) {
            return distrito + ", " + ciudad;
        }
        if (!ciudad.isEmpty()) return ciudad;
        if (!distrito.isEmpty()) return distrito;
        return String.format(Locale.ROOT, "%.6f, %.6f", latitud, longitud);
    }

    private static String limpio(String texto) { return texto == null ? "" : texto.trim(); }
}
