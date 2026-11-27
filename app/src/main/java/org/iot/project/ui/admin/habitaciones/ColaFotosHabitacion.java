package org.iot.project.ui.admin.habitaciones;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Cola de una imagen por vez. El UUID permanece estable hasta confirmar su resultado. */
final class ColaFotosHabitacion {
    static final class Entrada {
        final String solicitudId, uri;
        Entrada(String solicitudId, String uri) { this.solicitudId = solicitudId; this.uri = uri; }
    }

    static final class Estado {
        final int confirmadas, total;
        final boolean enviando;
        final String error;
        Estado(int confirmadas, int total, boolean enviando, String error) {
            this.confirmadas = confirmadas; this.total = total; this.enviando = enviando; this.error = error;
        }
        boolean pendientes() { return confirmadas < total; }
        boolean terminada() { return total > 0 && confirmadas == total; }
    }

    private String usuario, hotel;
    private final List<Entrada> entradas = new ArrayList<>();
    private int confirmadas;
    private boolean enviando;
    private String error;

    void preparar(String usuario, String hotel, List<String> uris, int disponibles) {
        if (enviando || pendientes()) throw new IllegalArgumentException("Reintenta o descarta primero las fotos pendientes.");
        if (uris == null) throw new IllegalArgumentException("Selecciona las imágenes del dispositivo.");
        LinkedHashSet<String> distintas = new LinkedHashSet<>(uris);
        int limite = Math.min(4, Math.max(0, disponibles));
        if (usuario == null || hotel == null || distintas.isEmpty() || distintas.size() > limite)
            throw new IllegalArgumentException("Selecciona como máximo " + limite + " fotos para esta habitación.");
        for (String uri : distintas) if (uri == null || !uri.startsWith("content://"))
            throw new IllegalArgumentException("Selecciona las imágenes mediante el selector del dispositivo.");
        limpiar(); this.usuario = usuario; this.hotel = hotel;
        for (String uri : distintas) entradas.add(new Entrada(UUID.randomUUID().toString(), uri));
    }

    Entrada iniciar() {
        if (enviando || !pendientes()) return null;
        enviando = true; error = null;
        return entradas.get(confirmadas);
    }

    boolean confirmar(String solicitudId) {
        if (!actual(solicitudId)) return false;
        confirmadas++; enviando = false; error = null;
        return true;
    }

    boolean fallar(String solicitudId, String mensaje) {
        if (!actual(solicitudId)) return false;
        enviando = false;
        error = mensaje == null || mensaje.isBlank() ? "No se confirmó la subida. Reintenta para comprobar su resultado." : mensaje;
        return true;
    }

    boolean descartar() { if (enviando) return false; limpiar(); return true; }
    void limpiar() { entradas.clear(); usuario = null; hotel = null; confirmadas = 0; enviando = false; error = null; }
    boolean contexto(String uid, String hotelId) { return Objects.equals(usuario, uid) && Objects.equals(hotel, hotelId); }
    boolean pendientes() { return confirmadas < entradas.size(); }
    Estado estado() { return new Estado(confirmadas, entradas.size(), enviando, error); }
    List<Entrada> entradas() { return Collections.unmodifiableList(new ArrayList<>(entradas)); }
    String usuario() { return usuario; }
    String hotel() { return hotel; }

    void restaurar(String uid, String hotelId, List<String> ids, List<String> uris, int confirmadas) {
        limpiar();
        if (uid == null || hotelId == null || ids == null || uris == null || ids.size() != uris.size()
                || ids.size() > 4 || confirmadas < 0 || confirmadas > ids.size()) return;
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i), uri = uris.get(i);
            try { if (!UUID.fromString(id).toString().equals(id) || uri == null || !uri.startsWith("content://")) return; }
            catch (RuntimeException invalida) { return; }
        }
        this.usuario = uid; this.hotel = hotelId; this.confirmadas = confirmadas;
        for (int i = 0; i < ids.size(); i++) entradas.add(new Entrada(ids.get(i), uris.get(i)));
        if (pendientes()) error = "La subida se interrumpió. Reintenta para comprobar y completar las fotos pendientes.";
    }

    private boolean actual(String solicitudId) {
        return enviando && pendientes() && entradas.get(confirmadas).solicitudId.equals(solicitudId);
    }
}
