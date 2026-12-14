package org.iot.project.models;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Aeropuerto que corresponde a la zona de funcionamiento del hotel.
 *
 * <p>El sistema no tiene todavía un catálogo administrable de zonas: esta tabla
 * es la fuente única mientras el alcance académico no incluya ese módulo. La
 * zona se deduce de la ciudad del hotel y el aeropuerto se propone como valor
 * inicial editable en la solicitud de taxi.
 */
public final class ZonaAeropuerto {

    private static final Map<String, String> AEROPUERTOS = new LinkedHashMap<>();

    static {
        AEROPUERTOS.put("lima", "Aeropuerto Internacional Jorge Chávez");
        AEROPUERTOS.put("callao", "Aeropuerto Internacional Jorge Chávez");
        AEROPUERTOS.put("cusco", "Aeropuerto Internacional Alejandro Velasco Astete");
        AEROPUERTOS.put("cuzco", "Aeropuerto Internacional Alejandro Velasco Astete");
        AEROPUERTOS.put("arequipa", "Aeropuerto Internacional Alfredo Rodríguez Ballón");
        AEROPUERTOS.put("trujillo", "Aeropuerto Internacional Capitán FAP Carlos Martínez de Pinillos");
        AEROPUERTOS.put("chiclayo", "Aeropuerto Internacional Capitán FAP José Abelardo Quiñones");
        AEROPUERTOS.put("piura", "Aeropuerto Internacional Capitán FAP Guillermo Concha Iberico");
        AEROPUERTOS.put("iquitos", "Aeropuerto Internacional Coronel FAP Francisco Secada Vignetta");
        AEROPUERTOS.put("juliaca", "Aeropuerto Internacional Inca Manco Cápac");
        AEROPUERTOS.put("puno", "Aeropuerto Internacional Inca Manco Cápac");
        AEROPUERTOS.put("tacna", "Aeropuerto Internacional Coronel FAP Carlos Ciriani Santa Rosa");
        AEROPUERTOS.put("huaraz", "Aeropuerto Comandante FAP Germán Arias Graziani");
        AEROPUERTOS.put("tarapoto", "Aeropuerto Cadete FAP Guillermo del Castillo Paredes");
        AEROPUERTOS.put("pucallpa", "Aeropuerto Internacional FAP David Abensur Rengifo");
        AEROPUERTOS.put("puerto maldonado", "Aeropuerto Padre Aldamiz");
    }

    private ZonaAeropuerto() {
    }

    /** Zona de funcionamiento: la ciudad del hotel, ya limpia. */
    @NonNull
    public static String zona(@Nullable Hotel hotel) {
        if (hotel == null || hotel.getCiudad() == null) return "";
        return hotel.getCiudad().trim();
    }

    /**
     * Aeropuerto sugerido para el hotel. Si la ciudad no está en la tabla se
     * devuelve un texto genérico editable, nunca un aeropuerto de otra zona.
     */
    @NonNull
    public static String paraHotel(@Nullable Hotel hotel) {
        String ciudad = zona(hotel);
        if (ciudad.isEmpty()) return "Aeropuerto";
        String clave = normalizar(ciudad);
        String aeropuerto = AEROPUERTOS.get(clave);
        if (aeropuerto != null) return aeropuerto;
        String distrito = hotel != null && hotel.getDistrito() != null
                ? normalizar(hotel.getDistrito()) : "";
        aeropuerto = AEROPUERTOS.get(distrito);
        return aeropuerto != null ? aeropuerto : "Aeropuerto de " + ciudad;
    }

    @NonNull
    private static String normalizar(@Nullable String texto) {
        if (texto == null) return "";
        String plano = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return plano.trim().toLowerCase(Locale.ROOT);
    }
}
