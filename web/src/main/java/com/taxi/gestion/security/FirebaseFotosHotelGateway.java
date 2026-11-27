package com.taxi.gestion.security;

import com.google.api.gax.rpc.ApiException;
import com.google.api.gax.rpc.StatusCode;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.FieldValue;
import com.google.cloud.firestore.Firestore;
import com.taxi.gestion.dto.response.FotoHotelResponse;
import com.taxi.gestion.dto.response.FotoHabitacionResponse;
import com.taxi.gestion.exception.AccesoNoAutorizadoException;
import com.taxi.gestion.exception.ConflictoEstadoException;
import com.taxi.gestion.exception.FotoHotelNoDisponibleException;
import com.taxi.gestion.service.FirmaFotoHotel;
import com.taxi.gestion.service.FotosHotelGateway;
import com.taxi.gestion.service.FotosHotelService;
import com.taxi.gestion.service.FotosHabitacionGateway;
import com.taxi.gestion.service.FotosHabitacionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

@Component
public final class FirebaseFotosHotelGateway implements FotosHotelGateway, FotosHabitacionGateway {
    private final TokensFirebaseAdmin tokens;
    private final FirmaFotoHotel firmas;
    private final String proyecto;
    public FirebaseFotosHotelGateway(TokensFirebaseAdmin tokens, FirmaFotoHotel firmas,
            @Value("${FIREBASE_PROJECT_ID:}") String proyecto) {
        this.tokens = tokens; this.firmas = firmas; this.proyecto = proyecto == null ? "" : proyecto.trim();
    }

    @Override public List<String> verificarAsignacion(String uid, String hotelId) {
        return ejecutar(() -> {
            if (uid == null || uid.isBlank() || uid.contains("/")) throw prohibido();
            Firestore db = db();
            Map<String, Object> perfil = db.collection("usuarios").document(uid).get().get(15, TimeUnit.SECONDS).getData();
            Map<String, Object> hotel = db.collection("hoteles").document(hotelId).get().get(15, TimeUnit.SECONDS).getData();
            comprobarAsignacion(uid, hotelId, perfil, hotel);
            return fotos(hotel);
        });
    }
    @Override public Map<String, Object> buscarOperacion(String id) {
        return ejecutar(() -> db().collection("subidasFotosHotel").document(id).get().get(15, TimeUnit.SECONDS).getData());
    }
    @Override public Map<String, Object> reservarOperacion(String id, Map<String, Object> datos) {
        return reservar("subidasFotosHotel", id, datos);
    }
    @Override public Map<String, Object> buscarOperacionHabitacion(String id) {
        return ejecutar(() -> db().collection("subidasFotosHabitacion").document(id).get().get(15, TimeUnit.SECONDS).getData());
    }
    @Override public Map<String, Object> reservarOperacionHabitacion(String id, Map<String, Object> datos) {
        return reservar("subidasFotosHabitacion", id, datos);
    }
    private Map<String, Object> reservar(String coleccion, String id, Map<String, Object> datos) {
        return ejecutar(() -> {
            DocumentReference referencia = db().collection(coleccion).document(id);
            try { referencia.create(datos).get(15, TimeUnit.SECONDS); return new HashMap<>(datos); }
            catch (ExecutionException fallo) {
                if (fallo.getCause() instanceof ApiException api
                        && api.getStatusCode().getCode() == StatusCode.Code.ALREADY_EXISTS)
                    return referencia.get().get(15, TimeUnit.SECONDS).getData();
                throw fallo;
            }
        });
    }
    @Override public List<String> verificarHabitacion(String uid, String hotelId, String habitacionId) {
        return ejecutar(() -> {
            if (uid == null || uid.isBlank() || uid.contains("/")) throw prohibido();
            Firestore db = db();
            Map<String, Object> perfil = db.collection("usuarios").document(uid).get().get(15, TimeUnit.SECONDS).getData();
            Map<String, Object> hotel = db.collection("hoteles").document(hotelId).get().get(15, TimeUnit.SECONDS).getData();
            comprobarAsignacion(uid, hotelId, perfil, hotel);
            return fotosHabitacion(habitaciones(hotel, hotelId), habitacionId);
        });
    }
    @Override public FotoHabitacionResponse confirmarHabitacion(String id, Map<String, Object> operacion, String url) {
        return ejecutar(() -> {
            String uid = (String) operacion.get("uid"), hotelId = (String) operacion.get("hotelId");
            String habitacionId = (String) operacion.get("habitacionId");
            Firestore db = db();
            DocumentReference perfilRef = db.collection("usuarios").document(uid);
            DocumentReference hotelRef = db.collection("hoteles").document(hotelId);
            DocumentReference operacionRef = db.collection("subidasFotosHabitacion").document(id);
            return db.runTransaction(tx -> {
                Map<String, Object> perfil = tx.get(perfilRef).get().getData();
                Map<String, Object> hotel = tx.get(hotelRef).get().getData();
                Map<String, Object> actual = tx.get(operacionRef).get().getData();
                comprobarAsignacion(uid, hotelId, perfil, hotel);
                if (!firmas.valida(actual) || !firmas.valida(operacion)
                        || !mismosDatos(actual, operacion) || !habitacionId.equals(actual.get("habitacionId")))
                    throw new ConflictoEstadoException("La subida contiene otra habitacion o imagen. Seleccionala de nuevo.");
                List<Map<String, Object>> habitaciones = habitaciones(hotel, hotelId);
                List<String> fotos = fotosHabitacion(habitaciones, habitacionId);
                if (Boolean.TRUE.equals(actual.get("completa")) && !url.equals(actual.get("url")))
                    throw new ConflictoEstadoException("El proveedor no confirmo la misma fotografia");
                if (Boolean.TRUE.equals(actual.get("completa")) && !fotos.contains(url))
                    throw new ConflictoEstadoException("La fotografia ya fue retirada de la habitacion");
                if (!fotos.contains(url)) {
                    asociarFotoHabitacion(habitaciones, habitacionId, url);
                    tx.update(hotelRef, Map.of("habitaciones", habitaciones, "actualizadoEn", FieldValue.serverTimestamp()));
                    fotos.add(url);
                }
                Map<String, Object> completa = new HashMap<>(operacion);
                completa.put("actualizadoEn", FieldValue.serverTimestamp());
                tx.set(operacionRef, completa);
                return new FotoHabitacionResponse(hotelId, habitacionId, (String) operacion.get("solicitudId"), url, fotos);
            }).get(20, TimeUnit.SECONDS);
        });
    }
    @Override public FotoHotelResponse confirmar(String id, Map<String, Object> operacion, String url) {
        return ejecutar(() -> {
            String uid = (String) operacion.get("uid"), hotelId = (String) operacion.get("hotelId");
            Firestore db = db();
            DocumentReference perfilRef = db.collection("usuarios").document(uid);
            DocumentReference hotelRef = db.collection("hoteles").document(hotelId);
            DocumentReference operacionRef = db.collection("subidasFotosHotel").document(id);
            return db.runTransaction(tx -> {
                Map<String, Object> perfil = tx.get(perfilRef).get().getData();
                Map<String, Object> hotel = tx.get(hotelRef).get().getData();
                Map<String, Object> actual = tx.get(operacionRef).get().getData();
                comprobarAsignacion(uid, hotelId, perfil, hotel);
                if (!firmas.valida(actual) || !firmas.valida(operacion)
                        || !mismosDatos(actual, operacion)) throw new ConflictoEstadoException(
                        "La subida contiene datos diferentes. Selecciona la imagen otra vez.");
                List<String> fotos = fotos(hotel);
                if (Boolean.TRUE.equals(actual.get("completa")) && !url.equals(actual.get("url")))
                    throw new ConflictoEstadoException("El proveedor no confirmo la misma fotografia");
                if (Boolean.TRUE.equals(actual.get("completa")) && !fotos.contains(url))
                    throw new ConflictoEstadoException("La fotografia ya fue retirada del hotel");
                if (!fotos.contains(url)) {
                    if (fotos.size() >= FotosHotelService.MAX_FOTOS) throw FotosHotelService.maximo();
                    fotos.add(url);
                    tx.update(hotelRef, Map.of("fotos", fotos, "actualizadoEn", FieldValue.serverTimestamp()));
                }
                Map<String, Object> completa = new HashMap<>(operacion);
                completa.put("actualizadoEn", FieldValue.serverTimestamp());
                tx.set(operacionRef, completa);
                return new FotoHotelResponse(hotelId, (String) operacion.get("solicitudId"), url, fotos);
            }).get(20, TimeUnit.SECONDS);
        });
    }

    static void comprobarAsignacion(String uid, String hotelId, Map<String, Object> perfil, Map<String, Object> hotel) {
        if (uid == null || uid.isBlank() || perfil == null || hotel == null
                || !"ADMIN_HOTEL".equals(perfil.get("rol")) || !Boolean.TRUE.equals(perfil.get("activo"))
                || !hotelId.equals(perfil.get("hotelId")) || !uid.equals(hotel.get("administradorId"))) throw prohibido();
    }
    static List<String> fotos(Map<String, Object> hotel) {
        return fotos(hotel, FotosHotelService.MAX_FOTOS);
    }
    private static List<String> fotos(Map<String, Object> hotel, int maximo) {
        Object valor = hotel.get("fotos");
        if (valor == null) return new ArrayList<>();
        if (!(valor instanceof List<?> lista) || lista.size() > maximo)
            throw new ConflictoEstadoException("Hay fotografias no validas. Actualiza los datos antes de subir otra.");
        List<String> fotos = new ArrayList<>();
        for (Object item : lista) {
            if (!(item instanceof String url) || url.length() > 4096) throw new ConflictoEstadoException("La lista de fotografias no es valida");
            try {
                URI uri = URI.create(url);
                if ((!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme()))
                        || uri.getHost() == null || uri.getUserInfo() != null) throw new IllegalArgumentException();
            } catch (IllegalArgumentException fallo) { throw new ConflictoEstadoException("La lista de fotografias no es valida"); }
            if (!fotos.contains(url)) fotos.add(url);
        }
        return fotos;
    }
    static List<Map<String, Object>> habitaciones(Map<String, Object> hotel, String hotelId) {
        Object valor = hotel.get("habitaciones");
        if (valor == null) return new ArrayList<>();
        if (!(valor instanceof List<?> lista) || lista.size() > 10)
            throw new ConflictoEstadoException("El hotel contiene habitaciones no validas");
        List<Map<String, Object>> habitaciones = new ArrayList<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (Object item : lista) {
            if (!(item instanceof Map<?, ?> original) || !(original.get("id") instanceof String id)
                    || id.isBlank() || !ids.add(id) || !hotelId.equals(original.get("hotelId")))
                throw new ConflictoEstadoException("El hotel contiene habitaciones duplicadas o de otro hotel");
            Map<String, Object> copia = new HashMap<>();
            for (Map.Entry<?, ?> entrada : original.entrySet()) {
                if (!(entrada.getKey() instanceof String clave))
                    throw new ConflictoEstadoException("La habitacion contiene campos no validos");
                copia.put(clave, entrada.getValue());
            }
            habitaciones.add(copia);
        }
        return habitaciones;
    }
    static List<String> fotosHabitacion(List<Map<String, Object>> habitaciones, String habitacionId) {
        return fotos(habitacion(habitaciones, habitacionId), FotosHabitacionService.MAX_FOTOS);
    }
    static void asociarFotoHabitacion(List<Map<String, Object>> habitaciones, String habitacionId, String url) {
        Map<String, Object> habitacion = habitacion(habitaciones, habitacionId);
        List<String> fotos = fotos(habitacion, FotosHabitacionService.MAX_FOTOS);
        if (!fotos.contains(url)) {
            if (fotos.size() >= FotosHabitacionService.MAX_FOTOS) throw FotosHabitacionService.maximo();
            fotos.add(url);
            habitacion.put("fotos", fotos);
        }
    }
    private static Map<String, Object> habitacion(List<Map<String, Object>> habitaciones, String habitacionId) {
        return habitaciones.stream().filter(item -> habitacionId.equals(item.get("id"))).findFirst()
                .orElseThrow(() -> new ConflictoEstadoException("Guarda la habitacion antes de subir sus fotografias. Si fue eliminada, actualiza la lista."));
    }
    private static boolean mismosDatos(Map<String, Object> a, Map<String, Object> b) {
        return List.of("uid", "hotelId", "solicitudId", "sha256", "publicId").stream()
                .allMatch(campo -> b.get(campo).equals(a.get(campo)));
    }
    private Firestore db() throws Exception {
        if (proyecto.isBlank()) throw new FotoHotelNoDisponibleException();
        return tokens.firestore(proyecto);
    }
    private static AccesoNoAutorizadoException prohibido() {
        return new AccesoNoAutorizadoException("Solo el administrador activo asignado a este hotel puede subir sus fotografias");
    }
    private static <T> T ejecutar(Callable<T> trabajo) {
        try { return trabajo.call(); }
        catch (AccesoNoAutorizadoException | ConflictoEstadoException | FotoHotelNoDisponibleException fallo) { throw fallo; }
        catch (InterruptedException fallo) { Thread.currentThread().interrupt(); throw new FotoHotelNoDisponibleException(); }
        catch (ExecutionException fallo) {
            Throwable causa = fallo;
            for (int nivel = 0; causa != null && nivel < 12; nivel++, causa = causa.getCause()) {
                if (causa instanceof AccesoNoAutorizadoException denegado) throw denegado;
                if (causa instanceof ConflictoEstadoException conflicto) throw conflicto;
            }
            throw new FotoHotelNoDisponibleException();
        }
        catch (Exception fallo) { throw new FotoHotelNoDisponibleException(); }
    }
}
