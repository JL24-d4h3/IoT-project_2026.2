package org.iot.project.data.firebase;

import org.iot.project.models.Booking;
import org.iot.project.models.BookingStatus;
import org.iot.project.models.Review;

import java.net.URI;
import java.time.LocalDate;
import java.time.DateTimeException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Contrato de las reseñas de una estadía; no mezcla valoraciones de taxistas. */
public final class ResenaHotelFirebase {
    private ResenaHotelFirebase() { }

    public static String validarPedido(float rating, String comentario) {
        if (!Float.isFinite(rating) || rating < Review.RATING_MIN || rating > Review.RATING_MAX
                || comentario == null || comentario.trim().isEmpty() || comentario.trim().length() > 2000) {
            throw new IllegalArgumentException("Indica una valoración de 1 a 10 y un comentario de hasta 2000 caracteres.");
        }
        return comentario.trim();
    }

    public static void exigirReserva(Booking reserva, String uid, String hotelId) {
        if (!uid.equals(reserva.getClienteId()) || !hotelId.equals(reserva.getHotelId())) {
            throw new IllegalArgumentException("Esta reserva no pertenece a tu cuenta o a este hotel.");
        }
        if (reserva.getEstado() != BookingStatus.FINALIZADA) {
            throw new IllegalArgumentException("Solo puedes valorar una estadía finalizada.");
        }
    }

    /** Acepta también documentos creados antes de añadir el campo hotelId explícito. */
    public static Review desde(String id, String hotelId, Map<String, Object> datos) {
        BookingFirebase.exigirId(id);
        BookingFirebase.exigirId(hotelId);
        if (datos == null || !id.equals(texto(datos, "id"))
                || !id.equals(texto(datos, "bookingId"))
                || !hotelId.equals(texto(datos, "entidadId"))
                || (datos.containsKey("hotelId") && !hotelId.equals(texto(datos, "hotelId")))) {
            throw new IllegalArgumentException("La reseña no corresponde a esta estadía y hotel.");
        }
        BookingFirebase.exigirId(texto(datos, "clienteId"));
        String autor = texto(datos, "autorNombre").trim();
        Object valor = datos.get("rating");
        if (!(valor instanceof Number) || autor.isEmpty() || autor.length() > 500) {
            throw new IllegalArgumentException("La reseña tiene datos inválidos.");
        }
        double numero = ((Number) valor).doubleValue();
        if (!Double.isFinite(numero) || numero < Review.RATING_MIN || numero > Review.RATING_MAX) {
            throw new IllegalArgumentException("La reseña tiene una valoración inválida.");
        }
        float rating = (float) numero;
        String comentario = validarPedido(rating, texto(datos, "comentario"));
        LocalDate fecha;
        try {
            fecha = LocalDate.parse(texto(datos, "fecha"));
        } catch (DateTimeException error) {
            throw new IllegalArgumentException("La reseña tiene una fecha inválida.");
        }
        return new Review(id, hotelId, autor, rating, comentario, fecha)
                .withAutorFoto(foto(datos.get("autorFotoUrl")));
    }

    public static Map<String, Object> datos(Review resena, String uid) {
        BookingFirebase.exigirId(uid);
        Map<String, Object> datos = new HashMap<>(BookingFirebase.valoracion(resena));
        datos.put("hotelId", resena.getEntidadId());
        datos.put("clienteId", uid);
        datos.put("bookingId", resena.getId());
        return datos;
    }

    public static void exigirMismoPedido(Review previa, float rating, String comentario) {
        if (Math.abs(previa.getRating() - rating) > 0.001f || !previa.getComentario().equals(comentario)) {
            throw new IllegalArgumentException("Esta estadía ya tiene una valoración registrada.");
        }
    }

    /** La identidad de la reserva hace idempotente el conteo al reintentar. */
    public static Resumen resumir(List<Review> resenas, Review actual) {
        Map<String, Review> unicas = new LinkedHashMap<>();
        for (Review resena : resenas) agregar(unicas, resena);
        if (actual != null) agregar(unicas, actual);
        double suma = 0;
        for (Review resena : unicas.values()) suma += resena.getRating();
        return new Resumen(unicas.size(), suma);
    }

    private static void agregar(Map<String, Review> unicas, Review resena) {
        if (!unicas.isEmpty() && !unicas.values().iterator().next().getEntidadId().equals(resena.getEntidadId())) {
            throw new IllegalArgumentException("Las reseñas pertenecen a hoteles diferentes.");
        }
        Review previa = unicas.putIfAbsent(resena.getId(), resena);
        if (previa != null) {
            if (!previa.getEntidadId().equals(resena.getEntidadId())) {
                throw new IllegalArgumentException("Las reseñas pertenecen a hoteles diferentes.");
            }
            exigirMismoPedido(previa, resena.getRating(), resena.getComentario());
        }
    }

    public static long revision(Map<String, Object> hotel) {
        if (hotel == null) throw new IllegalArgumentException("No encontramos el hotel de esta reserva.");
        Object valor = hotel.get("resenasRevision");
        if (valor == null) return 0;
        if (!(valor instanceof Number) || ((Number) valor).doubleValue() < 0
                || ((Number) valor).doubleValue() != ((Number) valor).longValue()
                || ((Number) valor).longValue() == Long.MAX_VALUE) {
            throw new IllegalArgumentException("No pudimos leer el resumen de reseñas del hotel.");
        }
        return ((Number) valor).longValue();
    }

    private static String texto(Map<String, Object> datos, String campo) {
        Object valor = datos.get(campo);
        if (!(valor instanceof String)) throw new IllegalArgumentException("La reseña tiene datos incompletos.");
        return (String) valor;
    }

    private static String foto(Object valor) {
        if (!(valor instanceof String) || ((String) valor).trim().isEmpty()) return null;
        try {
            URI uri = URI.create(((String) valor).trim());
            return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getUserInfo() == null ? uri.toString() : null;
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    public static final class Resumen {
        public final int cantidad;
        public final double suma;
        public final double promedio;
        private Resumen(int cantidad, double suma) {
            this.cantidad = cantidad;
            this.suma = suma;
            this.promedio = cantidad == 0 ? 0 : suma / cantidad;
        }
    }
}
