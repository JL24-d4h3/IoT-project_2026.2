package com.taxi.gestion.service;

import com.google.cloud.firestore.FieldValue;
import com.taxi.gestion.dto.request.RegistrarAdministradorRequest;
import com.taxi.gestion.dto.response.AdministradorHotelResponse;
import com.taxi.gestion.exception.AccesoNoAutorizadoException;
import com.taxi.gestion.exception.ConflictoEstadoException;
import com.taxi.gestion.exception.ReglaNegocioException;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Alta en dos servicios: guarda pasos durables y reanuda sin borrar ni promover otras cuentas. */
@Service
public class RegistroAdministradoresService {
    private final RegistroAdministradoresGateway firebase;
    private final FirmaAltaAdministrador firmas;

    public RegistroAdministradoresService(RegistroAdministradoresGateway firebase, FirmaAltaAdministrador firmas) {
        this.firebase = firebase; this.firmas = firmas;
    }

    public AdministradorHotelResponse registrar(RegistrarAdministradorRequest request, String actor) {
        if (actor == null || actor.isBlank()) throw new AccesoNoAutorizadoException("Se requiere un superadministrador autenticado");
        String solicitud = uuid(request.getSolicitudId());
        String uid = "adminhotel_" + solicitud.replace("-", "");
        String nombres = nombre(request.getNombres());
        String apellidos = nombre(request.getApellidos());
        String email = limpio(request.getEmail()).toLowerCase(Locale.ROOT);
        String telefono = limpio(request.getTelefono());
        String contrasena = request.getContrasena();
        if (email.length() > 254 || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+") || telefono.length() > 30
                || contrasena == null
                || !contrasena.matches("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,128}$"))
            throw new ReglaNegocioException("Completa un correo valido y una contrasena de 8 a 128 caracteres "
                    + "con mayuscula, minuscula y numero");

        Map<String, Object> identidad = Map.of("uid", uid, "solicitudId", solicitud,
                "creadoPor", actor, "nombres", nombres, "apellidos", apellidos,
                "email", email, "telefono", telefono);
        Map<String, Object> reserva = firebase.buscarSolicitud(solicitud);
        if (reserva == null) {
            // Un UID creado fuera de esta solicitud nunca se transforma en administrador.
            if (firebase.buscarCuenta(uid) != null) {
                reserva = firebase.buscarSolicitud(solicitud);
                if (reserva == null) throw conflicto();
            } else {
                Map<String, Object> nueva = new HashMap<>(identidad);
                nueva.put("creadoEn", FieldValue.serverTimestamp());
                nueva.put("firmaServidor", firmas.firmar(nueva));
                reserva = firebase.reservarSolicitud(solicitud, nueva);
            }
        }
        comprobarReserva(reserva, identidad);

        RegistroAdministradoresGateway.Cuenta cuenta = firebase.buscarCuenta(uid);
        if (cuenta == null) cuenta = firebase.crearCuenta(uid, nombres + " " + apellidos, email, contrasena);
        if (!uid.equals(cuenta.uid()) || !email.equalsIgnoreCase(cuenta.email())) throw conflicto();
        if (cuenta.altaSolicitud() == null) {
            if (!cuenta.deshabilitada() || !(nombres + " " + apellidos).equals(cuenta.nombre())) throw conflicto();
            cuenta = firebase.asociarCuenta(uid, solicitud, actor);
        }
        if (!solicitud.equals(cuenta.altaSolicitud()) || !actor.equals(cuenta.altaActor())) throw conflicto();

        Map<String, Object> perfil = firebase.buscarPerfil(uid);
        if (perfil == null) {
            if (cuenta.altaCompleta() || !cuenta.deshabilitada()) throw conflicto();
            Map<String, Object> nuevo = new HashMap<>();
            nuevo.put("nombres", nombres); nuevo.put("apellidos", apellidos);
            nuevo.put("email", email); nuevo.put("telefono", telefono);
            nuevo.put("rol", "ADMIN_HOTEL"); nuevo.put("activo", true);
            nuevo.put("creadoPor", actor); nuevo.put("altaSolicitudId", solicitud);
            nuevo.put("altaCompleta", false);
            nuevo.put("creadoEn", FieldValue.serverTimestamp());
            nuevo.put("actualizadoEn", FieldValue.serverTimestamp());
            perfil = firebase.crearPerfil(uid, nuevo);
        }
        comprobarPerfil(perfil, actor, solicitud);
        // El estado durable de Auth no puede alterarse con las reglas amplias de Firestore.
        if (!cuenta.altaCompleta()) {
            if (!Boolean.TRUE.equals(perfil.get("activo"))) throw conflicto();
            if (!nombres.equals(perfil.get("nombres")) || !apellidos.equals(perfil.get("apellidos"))
                    || !email.equals(perfil.get("email")) || !telefono.equals(perfil.get("telefono"))
                    || (perfil.get("hotelId") != null && !"".equals(perfil.get("hotelId")))) throw conflicto();
            if (cuenta.deshabilitada()) cuenta = firebase.activarCuenta(uid, solicitud, actor);
            if (cuenta.altaCompleta()) return respuesta(uid, nombres, apellidos, email, telefono, cuenta, perfil);
            // Si la respuesta de activar se perdio, el siguiente intento lee Auth activo y termina aqui.
            firebase.completarPerfil(uid);
            firebase.completarCuenta(uid, solicitud, actor);
            return new AdministradorHotelResponse(uid, nombres, apellidos, email, telefono, "ADMIN_HOTEL", true, null);
        }
        // Repetir un alta terminada no reactiva una cuenta deshabilitada posteriormente.
        return respuesta(uid, nombres, apellidos, email, telefono, cuenta, perfil);
    }

    private void comprobarReserva(Map<String, Object> reserva, Map<String, Object> identidad) {
        if (reserva == null || !firmas.valida(reserva)
                || identidad.entrySet().stream().anyMatch(entry -> !entry.getValue().equals(reserva.get(entry.getKey()))))
            throw conflicto();
    }
    private static AdministradorHotelResponse respuesta(String uid, String nombres, String apellidos, String email,
            String telefono, RegistroAdministradoresGateway.Cuenta cuenta, Map<String, Object> perfil) {
        return new AdministradorHotelResponse(uid, nombres, apellidos, email, telefono, "ADMIN_HOTEL",
                Boolean.TRUE.equals(perfil.get("activo")) && !cuenta.deshabilitada(),
                perfil.get("hotelId") instanceof String hotel && !hotel.isBlank() ? hotel : null);
    }
    private static void comprobarPerfil(Map<String, Object> perfil, String actor, String solicitud) {
        if (perfil == null || !actor.equals(perfil.get("creadoPor")) || !solicitud.equals(perfil.get("altaSolicitudId"))
                || !"ADMIN_HOTEL".equals(perfil.get("rol"))) throw conflicto();
    }
    private static ConflictoEstadoException conflicto() {
        return new ConflictoEstadoException("La solicitud pertenece a otro registro o contiene datos diferentes. Inicia un nuevo formulario.");
    }
    private static String uuid(String valor) {
        if (valor == null || !valor.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
            throw new ReglaNegocioException("La solicitud debe tener un UUID valido");
        return UUID.fromString(valor).toString();
    }
    private static String nombre(String valor) {
        String texto = limpio(valor);
        if (texto.isBlank() || texto.length() > 100) throw new ReglaNegocioException("Completa nombres y apellidos de hasta 100 caracteres");
        return texto;
    }
    private static String limpio(String valor) { return valor == null ? "" : valor.trim(); }
}
