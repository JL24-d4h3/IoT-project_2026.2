package com.taxi.gestion.exception;

/** No expone cuerpos de respuestas del proveedor ni datos de credenciales. */
public final class RegistroAdministradorNoDisponibleException extends RuntimeException {
    public RegistroAdministradorNoDisponibleException() {
        super("No se confirmo el registro. Reintenta con los mismos datos para completarlo; no cambies la solicitud.");
    }
}
