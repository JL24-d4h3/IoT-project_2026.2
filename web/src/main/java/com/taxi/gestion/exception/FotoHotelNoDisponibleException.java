package com.taxi.gestion.exception;

public final class FotoHotelNoDisponibleException extends RuntimeException {
    public FotoHotelNoDisponibleException() {
        super("No se pudo confirmar la subida. Reintenta la misma imagen para comprobar y completar la operacion.");
    }
}
