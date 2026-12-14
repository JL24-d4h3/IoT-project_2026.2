package org.iot.project.models;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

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
    private static final Map<String, Coordenadas> PUNTOS = new LinkedHashMap<>();
    private static final String JORGE_CHAVEZ = "Aeropuerto Internacional Jorge Chávez";
    private static final Coordenadas TERMINAL_LIMA;
    // Android puede devolver el distrito como localidad en lugar de la ciudad.
    private static final Set<String> DISTRITOS_LIMA_CALLAO = new HashSet<>(Arrays.asList(
            "ancon", "ate", "barranco", "brena", "carabayllo", "chaclacayo", "chorrillos",
            "cieneguilla", "comas", "el agustino", "independencia", "jesus maria", "la molina",
            "la victoria", "lima", "lince", "los olivos", "lurigancho", "lurigancho-chosica",
            "chosica", "lurin", "magdalena del mar", "miraflores", "pachacamac", "pucusana",
            "pueblo libre", "puente piedra", "punta hermosa", "punta negra", "rimac",
            "san bartolo", "san borja", "san isidro", "san juan de lurigancho",
            "san juan de miraflores", "san luis", "san martin de porres", "san miguel",
            "santa anita", "santa maria del mar", "santa rosa", "santiago de surco", "surco",
            "surquillo", "villa el salvador", "villa maria del triunfo",
            "bellavista", "callao", "carmen de la legua reynoso", "carmen de la legua-reynoso",
            "la perla", "la punta", "mi peru", "ventanilla"));

    /** La latitud y la longitud del destino siempre viajan juntas. */
    public static final class Coordenadas {
        public final double latitud;
        public final double longitud;

        Coordenadas(double latitud, double longitud) {
            if (!Double.isFinite(latitud) || !Double.isFinite(longitud)
                    || Math.abs(latitud) > 90 || Math.abs(longitud) > 180) {
                throw new IllegalArgumentException("Las coordenadas de destino no son válidas.");
            }
            this.latitud = latitud;
            this.longitud = longitud;
        }
    }

    static {
        // Punto de referencia del nuevo terminal de pasajeros. Fuentes en docs/MAPAS_UBICACION.md.
        TERMINAL_LIMA = registrar(JORGE_CHAVEZ, -12.029796, -77.116329,
                "Lima", "Lima Metropolitana", "Provincia de Lima", "Cercado de Lima",
                "Callao", "Provincia Constitucional del Callao", "Prov. Const. del Callao",
                "Lima Metropolitana y Callao");
        PUNTOS.put("aeropuerto jorge chavez", TERMINAL_LIMA);
        PUNTOS.put("jorge chavez", TERMINAL_LIMA);
        registrar("Aeropuerto Internacional Alejandro Velasco Astete",
                -13.535700, -71.938797, "Cusco", "Cuzco");
        registrar("Aeropuerto Internacional Alfredo Rodríguez Ballón",
                -16.340786, -71.569485, "Arequipa");
        registrar("Aeropuerto Internacional Capitán FAP Carlos Martínez de Pinillos",
                -8.082382, -79.108821, "Trujillo");
        registrar("Aeropuerto Internacional Capitán FAP José Abelardo Quiñones",
                -6.789223, -79.828254, "Chiclayo");
        registrar("Aeropuerto Internacional Capitán FAP Guillermo Concha Iberico",
                -5.205750, -80.616402, "Piura");
        registrar("Aeropuerto Internacional Coronel FAP Francisco Secada Vignetta",
                -3.784740, -73.308800, "Iquitos");
        registrar("Aeropuerto Internacional Inca Manco Cápac",
                -15.467689, -70.156530, "Juliaca", "Puno");
        registrar("Aeropuerto Internacional Coronel FAP Carlos Ciriani Santa Rosa",
                -18.053301, -70.275803, "Tacna");
        registrar("Aeropuerto Comandante FAP Germán Arias Graziani",
                -9.347440, -77.598396, "Huaraz");
        registrar("Aeropuerto Cadete FAP Guillermo del Castillo Paredes",
                -6.508740, -76.373199, "Tarapoto");
        registrar("Aeropuerto Internacional FAP David Abensur Rengifo",
                -8.378064, -74.574495, "Pucallpa");
        registrar("Aeropuerto Padre Aldamiz", -12.613600, -69.228600, "Puerto Maldonado");
    }

    private ZonaAeropuerto() {
    }

    private static Coordenadas registrar(String nombre, double lat, double lng, String... zonas) {
        Coordenadas punto = new Coordenadas(lat, lng);
        PUNTOS.put(normalizar(nombre), punto);
        for (String zona : zonas) AEROPUERTOS.put(normalizar(zona), nombre);
        return punto;
    }

    /** Solo se usa el punto si el nombre final del formulario identifica un aeropuerto conocido. */
    @Nullable
    public static Coordenadas coordenadas(@Nullable String nombre) {
        return PUNTOS.get(normalizar(nombre));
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
        String localidad = normalizar(ciudad);
        String aeropuerto = AEROPUERTOS.get(localidad);
        if (aeropuerto != null) return aeropuerto;
        if (hotel != null) {
            String distrito = normalizar(hotel.getDistrito());
            aeropuerto = AEROPUERTOS.get(distrito);
            if (aeropuerto != null) return aeropuerto;
            String lugar = localidad.isEmpty() ? distrito : localidad;
            if (DISTRITOS_LIMA_CALLAO.contains(lugar.replaceFirst(",\\s*(lima|lima metropolitana|callao)$", ""))
                    && cercaDeLima(hotel)) return JORGE_CHAVEZ;
        }
        return ciudad.isEmpty() ? "Aeropuerto" : "Aeropuerto de " + ciudad;
    }

    /** Evita confundir distritos homónimos de otras regiones al recibir solo la localidad. */
    private static boolean cercaDeLima(Hotel hotel) {
        if (hotel.getLatitud() == 0d && hotel.getLongitud() == 0d) return true;
        return Math.abs(hotel.getLatitud() - TERMINAL_LIMA.latitud) < 1
                && Math.abs(hotel.getLongitud() - TERMINAL_LIMA.longitud) < 1;
    }

    @NonNull
    private static String normalizar(@Nullable String texto) {
        if (texto == null) return "";
        String plano = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return plano.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ")
                .replaceFirst(",\\s*peru$", "");
    }
}
