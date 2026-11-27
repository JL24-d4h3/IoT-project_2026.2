package com.taxi.gestion.service;

import java.util.Map;

/** Adaptador separable de los SDK para probar recuperacion sin consultar Firebase real. */
public interface RegistroAdministradoresGateway {
    record Cuenta(String uid, String email, String nombre, boolean deshabilitada,
                  String altaSolicitud, String altaActor, boolean altaCompleta) { }
    Map<String, Object> buscarSolicitud(String solicitudId);
    Map<String, Object> reservarSolicitud(String solicitudId, Map<String, Object> datos);
    Cuenta buscarCuenta(String uid);
    Cuenta crearCuenta(String uid, String nombres, String email, String contrasena);
    Map<String, Object> buscarPerfil(String uid);
    Map<String, Object> crearPerfil(String uid, Map<String, Object> datos);
    Cuenta asociarCuenta(String uid, String solicitud, String actor);
    Cuenta activarCuenta(String uid, String solicitud, String actor);
    void completarCuenta(String uid, String solicitud, String actor);
    void completarPerfil(String uid);
}
