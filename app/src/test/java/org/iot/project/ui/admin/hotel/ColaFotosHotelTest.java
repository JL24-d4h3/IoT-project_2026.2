package org.iot.project.ui.admin.hotel;

import org.junit.Test;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import static org.junit.Assert.*;

public class ColaFotosHotelTest {
    @Test public void enviaUnaFotoPorVezYNoAceptaConfirmacionesDuplicadas() {
        ColaFotosHotel cola = nueva();
        cola.preparar("admin", "hotel", List.of("content://fotos/1", "content://fotos/2"), 2);
        ColaFotosHotel.Entrada primera = cola.iniciar();
        assertNull(cola.iniciar());
        assertFalse(cola.confirmar("otra"));
        assertTrue(cola.confirmar(primera.solicitudId));
        assertFalse(cola.confirmar(primera.solicitudId));
        assertEquals(1, cola.estado().confirmadas);
        assertEquals("content://fotos/2", cola.iniciar().uri);
    }

    @Test public void unFalloParcialConservaElUuidYLasFotosYaConfirmadas() {
        ColaFotosHotel cola = nueva();
        cola.preparar("admin", "hotel", List.of("content://fotos/1", "content://fotos/2"), 2);
        cola.confirmar(cola.iniciar().solicitudId);
        ColaFotosHotel.Entrada segunda = cola.iniciar();
        assertTrue(cola.fallar(segunda.solicitudId, "No se confirmó el resultado"));
        assertEquals(1, cola.estado().confirmadas);
        assertEquals(2, cola.estado().total);
        assertEquals(segunda.solicitudId, cola.iniciar().solicitudId);
        assertTrue(cola.confirmar(segunda.solicitudId));
        assertTrue(cola.estado().terminada());
        assertFalse(cola.pendientes());
    }

    @Test public void restaurarNoReenviaAutomaticamenteYConservaLaIdentidadDeLaSolicitud() {
        ColaFotosHotel cola = nueva();
        cola.preparar("admin", "hotel", List.of("content://fotos/1", "content://fotos/2"), 2);
        cola.confirmar(cola.iniciar().solicitudId);
        String pendiente = cola.iniciar().solicitudId;
        ColaFotosHotel restaurada = nueva();
        restaurada.restaurar(cola.usuario(), cola.hotel(), cola.entradas().stream().map(e -> e.solicitudId).collect(Collectors.toList()),
                cola.entradas().stream().map(e -> e.uri).collect(Collectors.toList()), cola.estado().confirmadas);
        assertFalse(restaurada.estado().enviando);
        assertNotNull(restaurada.estado().error);
        assertEquals(1, restaurada.estado().confirmadas);
        assertEquals(pendiente, restaurada.iniciar().solicitudId);
    }

    @Test public void noDescartaUnaPeticionEnTransitoYDescartarNoEsUnaConfirmacion() {
        ColaFotosHotel cola = nueva();
        cola.preparar("admin", "hotel", List.of("content://fotos/1"), 1);
        String id = cola.iniciar().solicitudId;
        assertFalse(cola.descartar());
        cola.fallar(id, "Tiempo agotado");
        assertTrue(cola.descartar());
        assertFalse(cola.pendientes());
        assertEquals(0, cola.estado().confirmadas);
        assertNull(cola.iniciar());
        assertFalse(cola.confirmar(id));
    }

    @Test public void aplicaCapacidadYSoloAceptaUrisDelSelector() {
        ColaFotosHotel cola = nueva();
        assertThrows(IllegalArgumentException.class,
                () -> cola.preparar("admin", "hotel", List.of("content://fotos/1", "content://fotos/2"), 1));
        assertThrows(IllegalArgumentException.class,
                () -> cola.preparar("admin", "hotel", List.of("file:///privado/foto.jpg"), 1));
        assertThrows(IllegalArgumentException.class,
                () -> cola.preparar("admin", "hotel", IntStream.range(0, 13).mapToObj(i -> "content://fotos/" + i).collect(Collectors.toList()), 100));
        cola.preparar("admin", "hotel", List.of("content://fotos/1", "content://fotos/1"), 1);
        assertEquals(1, cola.estado().total);
    }

    @Test public void laColaPerteneceSoloAUnaCuentaYHotelYNoSeMezclaConOtroLote() {
        ColaFotosHotel cola = nueva();
        cola.preparar("admin", "hotel", List.of("content://fotos/1"), 1);
        assertTrue(cola.contexto("admin", "hotel"));
        assertFalse(cola.contexto("otro-admin", "hotel"));
        assertFalse(cola.contexto("admin", "otro-hotel"));
        assertThrows(IllegalArgumentException.class,
                () -> cola.preparar("admin", "hotel", List.of("content://fotos/2"), 1));
        cola.limpiar();
        assertEquals(0, cola.estado().total);
        assertFalse(cola.contexto("admin", "hotel"));
    }

    @Test public void datosDeRestauracionInvalidosNoGeneranEnvios() {
        ColaFotosHotel cola = nueva();
        cola.restaurar("admin", "hotel", List.of("no-es-uuid"), List.of("content://fotos/1"), 0);
        assertNull(cola.iniciar());
        assertEquals(0, cola.estado().total);
    }

    private static ColaFotosHotel nueva() { return new ColaFotosHotel(); }
}
