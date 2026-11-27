package org.iot.project.data.ubicacion;

import org.iot.project.models.UbicacionHotel;

import java.util.List;

/** Búsqueda y dirección inversa; las respuestas se entregan en el hilo principal. */
public interface GeocodificadorHotel {
    interface Respuesta {
        void exito(List<UbicacionHotel> ubicaciones);
        void error(String mensaje);
    }

    boolean disponible();
    void buscar(String consulta, Respuesta respuesta);
    void direccion(double latitud, double longitud, Respuesta respuesta);
}
