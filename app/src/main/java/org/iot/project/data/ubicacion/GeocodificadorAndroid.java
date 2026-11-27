package org.iot.project.data.ubicacion;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.os.Handler;
import android.os.Looper;

import org.iot.project.models.UbicacionHotel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** Servicio de geocodificación del dispositivo. No utiliza permisos GPS ni claves de Places. */
public final class GeocodificadorAndroid implements GeocodificadorHotel {
    private static final Locale ESPANOL_PERU = new Locale("es", "PE");
    private static final long ESPERA_MAXIMA_MS = 12_000L;
    private static final String SIN_SERVICIO = "La búsqueda de direcciones no está disponible en este dispositivo. Puedes elegir el punto en el mapa.";
    private final Context contexto;
    private final Handler principal = new Handler(Looper.getMainLooper());

    public GeocodificadorAndroid(Context contexto) {
        Context aplicacion = contexto.getApplicationContext();
        this.contexto = aplicacion == null ? contexto : aplicacion;
    }

    @Override public boolean disponible() {
        try { return Geocoder.isPresent(); }
        catch (RuntimeException fallo) { return false; }
    }

    @Override public void buscar(String consulta, Respuesta respuesta) {
        String texto = limpio(consulta);
        if (texto.length() < 3 || texto.length() > 200) {
            error(respuesta, "Escribe una ciudad o dirección de entre 3 y 200 caracteres.");
            return;
        }
        if (!disponible()) { error(respuesta, SIN_SERVICIO); return; }
        Solicitud solicitud = new Solicitud(respuesta,
                "No encontramos resultados. Prueba una ciudad o una dirección más completa.",
                "No pudimos buscar la dirección. Revisa la conexión o elige el punto en el mapa.");
        try {
            new Geocoder(contexto, ESPANOL_PERU).getFromLocationName(texto, 5, solicitud);
        } catch (RuntimeException fallo) {
            solicitud.fallar();
        }
    }

    @Override public void direccion(double latitud, double longitud, Respuesta respuesta) {
        if (!UbicacionHotel.coordenadasValidas(latitud, longitud)) {
            error(respuesta, "Selecciona una ubicación válida en el mapa.");
            return;
        }
        if (!disponible()) { error(respuesta, SIN_SERVICIO); return; }
        Solicitud solicitud = new Solicitud(respuesta,
                "No encontramos una dirección para ese punto. Puedes completar los datos del hotel.",
                "No pudimos consultar la dirección de ese punto. Puedes completar los datos del hotel.");
        try {
            new Geocoder(contexto, ESPANOL_PERU).getFromLocation(latitud, longitud, 1, solicitud);
        } catch (RuntimeException fallo) {
            solicitud.fallar();
        }
    }

    private final class Solicitud implements Geocoder.GeocodeListener {
        private final Respuesta respuesta;
        private final String sinResultados;
        private final String fallo;
        private final AtomicBoolean terminada = new AtomicBoolean();
        private final Runnable vencimiento;

        Solicitud(Respuesta respuesta, String sinResultados, String fallo) {
            this.respuesta = respuesta;
            this.sinResultados = sinResultados;
            this.fallo = fallo;
            vencimiento = () -> entregar(() -> respuesta.error(
                    "La consulta de dirección tardó demasiado. Reintenta o elige el punto en el mapa."));
            principal.postDelayed(vencimiento, ESPERA_MAXIMA_MS);
        }

        @Override public void onGeocode(List<Address> direcciones) {
            List<UbicacionHotel> datos = mapear(direcciones);
            if (datos.isEmpty()) entregar(() -> respuesta.error(sinResultados));
            else entregar(() -> respuesta.exito(datos));
        }

        @Override public void onError(String errorProveedor) { fallar(); }
        void fallar() { entregar(() -> respuesta.error(fallo)); }

        private void entregar(Runnable notificacion) {
            if (!terminada.compareAndSet(false, true)) return;
            principal.removeCallbacks(vencimiento);
            principal.post(notificacion);
        }
    }

    /** El proveedor puede devolver campos parciales o resultados repetidos. */
    static List<UbicacionHotel> mapear(List<Address> direcciones) {
        if (direcciones == null || direcciones.isEmpty()) return Collections.emptyList();
        List<UbicacionHotel> resultados = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        for (Address direccion : direcciones) {
            if (direccion == null) continue;
            try {
                if (!direccion.hasLatitude() || !direccion.hasLongitude()
                        || !UbicacionHotel.coordenadasValidas(direccion.getLatitude(), direccion.getLongitude())) continue;
                String calle = direccion.getMaxAddressLineIndex() >= 0 ? direccion.getAddressLine(0) : "";
                String ciudad = primero(direccion.getLocality(), direccion.getSubAdminArea(), direccion.getAdminArea());
                UbicacionHotel punto = new UbicacionHotel(direccion.getLatitude(), direccion.getLongitude(),
                        calle, ciudad, direccion.getSubLocality());
                String clave = punto.latitud + "|" + punto.longitud + "|" + punto.etiqueta().toLowerCase(Locale.ROOT);
                if (vistos.add(clave)) resultados.add(punto);
            } catch (RuntimeException invalido) {
                // Un resultado defectuoso no impide mostrar los demás ni expone errores del proveedor.
            }
        }
        return Collections.unmodifiableList(resultados);
    }

    private void error(Respuesta respuesta, String mensaje) { principal.post(() -> respuesta.error(mensaje)); }

    private static String primero(String... textos) {
        for (String texto : textos) if (!limpio(texto).isEmpty()) return limpio(texto);
        return "";
    }

    private static String limpio(String texto) { return texto == null ? "" : texto.trim(); }
}
