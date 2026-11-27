package org.iot.project.ui.admin.habitaciones;

import org.junit.Test;
import java.util.List;
import java.util.stream.Collectors;
import static org.junit.Assert.*;

public class ColaFotosHabitacionTest {
    @Test public void aplicaCuatroYElEspacioRestanteSinAceptarUnaQuinta() {
        ColaFotosHabitacion cola = new ColaFotosHabitacion();
        List<String> cuatro = List.of("content://fotos/1", "content://fotos/2", "content://fotos/3", "content://fotos/4");
        cola.preparar("admin", "hotel\0cuarto", cuatro, 12);
        assertEquals(4, cola.estado().total);
        cola.descartar();
        assertThrows(IllegalArgumentException.class, () -> cola.preparar("admin", "hotel\0cuarto",
                List.of("content://fotos/1", "content://fotos/2", "content://fotos/3", "content://fotos/4", "content://fotos/5"), 12));
        assertThrows(IllegalArgumentException.class, () -> cola.preparar("admin", "hotel\0cuarto", cuatro, 3));
    }
    @Test public void unFalloReintentaLaMismaSolicitudSinRepetirLaConfirmada() {
        ColaFotosHabitacion cola = new ColaFotosHabitacion();
        cola.preparar("admin", "hotel\0cuarto", List.of("content://fotos/1", "content://fotos/2"), 4);
        assertTrue(cola.confirmar(cola.iniciar().solicitudId));
        ColaFotosHabitacion.Entrada segunda = cola.iniciar();
        assertFalse(cola.descartar());
        assertTrue(cola.fallar(segunda.solicitudId, "Sin respuesta"));
        assertEquals(segunda.solicitudId, cola.iniciar().solicitudId);
        assertTrue(cola.confirmar(segunda.solicitudId));
        assertFalse(cola.confirmar(segunda.solicitudId));
        assertEquals(2, cola.estado().confirmadas);
    }
    @Test public void restauracionPreservaElDestinoYUuidSinReenviar() {
        ColaFotosHabitacion cola = new ColaFotosHabitacion();
        cola.preparar("admin", "hotel\0cuarto", List.of("content://fotos/1"), 1);
        String id = cola.iniciar().solicitudId;
        ColaFotosHabitacion siguiente = new ColaFotosHabitacion();
        siguiente.restaurar(cola.usuario(), cola.hotel(), cola.entradas().stream().map(e -> e.solicitudId).collect(Collectors.toList()),
                cola.entradas().stream().map(e -> e.uri).collect(Collectors.toList()), 0);
        assertTrue(siguiente.contexto("admin", "hotel\0cuarto"));
        assertFalse(siguiente.contexto("admin", "hotel\0otro-cuarto"));
        assertFalse(siguiente.estado().enviando);
        assertEquals(id, siguiente.iniciar().solicitudId);
    }
    @Test public void deduplicaYRechazaAccesoFueraDelSelector() {
        ColaFotosHabitacion cola = new ColaFotosHabitacion();
        cola.preparar("admin", "hotel\0cuarto", List.of("content://fotos/1", "content://fotos/1"), 1);
        assertEquals(1, cola.estado().total);
        cola.descartar();
        assertThrows(IllegalArgumentException.class, () -> cola.preparar("admin", "hotel\0cuarto", List.of("file:///privada.jpg"), 1));
    }
}
