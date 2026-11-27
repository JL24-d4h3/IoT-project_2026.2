package org.iot.project.data.rest;

import org.junit.Test;
import static org.junit.Assert.*;

public final class PreparadorImagenHotelTest {
    @Test public void conservaFotosPequenasSinAmpliarNiCambiarSuProporcion() {
        assertArrayEquals(new int[]{100, 80}, PreparadorImagenHotel.tamanos(100, 80));
        assertArrayEquals(new int[]{2048, 1024}, PreparadorImagenHotel.tamanos(2048, 1024));
    }

    @Test public void reducePaisajesYRetratosHastaElMismoLimite() {
        assertArrayEquals(new int[]{2048, 1536}, PreparadorImagenHotel.tamanos(4000, 3000));
        assertArrayEquals(new int[]{1536, 2048}, PreparadorImagenHotel.tamanos(3000, 4000));
    }

    @Test public void dimensionesExtremasNoDesbordanNiGeneranCeros() {
        assertArrayEquals(new int[]{2048, 2048}, PreparadorImagenHotel.tamanos(Integer.MAX_VALUE, Integer.MAX_VALUE));
        assertArrayEquals(new int[]{2048, 1}, PreparadorImagenHotel.tamanos(Integer.MAX_VALUE, 1));
        assertArrayEquals(new int[]{1, 2048}, PreparadorImagenHotel.tamanos(1, Integer.MAX_VALUE));
    }

    @Test public void rechazaImagenSinDimensionesUtilizables() {
        assertThrows(IllegalArgumentException.class, () -> PreparadorImagenHotel.tamanos(0, 100));
        assertThrows(IllegalArgumentException.class, () -> PreparadorImagenHotel.tamanos(100, -1));
    }
}
