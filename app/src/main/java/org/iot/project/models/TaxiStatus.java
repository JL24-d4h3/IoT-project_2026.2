package org.iot.project.models;

/**
 * Estados del servicio de taxi (RF-106). Los cinco primeros siguen el flujo;
 * CANCELADO es una salida terminal que solo admite una solicitud sin asignar.
 */
public enum TaxiStatus {

    SOLICITADO("Solicitado"),
    ASIGNADO("Asignado"),
    EN_CAMINO("En camino"),
    EN_TRASLADO("En traslado"),
    FINALIZADO("Finalizado"),
    CANCELADO("Cancelado");

    private final String displayName;

    TaxiStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    /**
     * Un estado solo puede avanzar al inmediatamente siguiente: el flujo es
     * SOLICITADO -> ASIGNADO -> EN CAMINO -> EN TRASLADO -> FINALIZADO.
     * SOLICITADO, ASIGNADO y EN CAMINO permiten cancelar antes de que el
     * traslado comience. Cualquier otro salto se rechaza.
     */
    public boolean canTransitionTo(TaxiStatus next) {
        if (next == CANCELADO) {
            return this == SOLICITADO || this == ASIGNADO || this == EN_CAMINO;
        }
        return isActive() && next != null && next != CANCELADO
                && next.ordinal() == this.ordinal() + 1;
    }

    public TaxiStatus next() {
        int nextOrdinal = ordinal() + 1;
        return isActive() && nextOrdinal <= FINALIZADO.ordinal() ? values()[nextOrdinal] : this;
    }

    public boolean isFinished() {
        return this == FINALIZADO;
    }

    /** El servicio sigue vivo: el conductor debe seguir reportando ubicacion (RC-025). */
    public boolean isActive() {
        return this != FINALIZADO && this != CANCELADO;
    }

    /**
     * El QR del cliente se muestra desde que hay conductor asignado. El cierre
     * sigue exigiendo EN_TRASLADO y la validación del backend.
     */
    public boolean allowsQrDisplay() {
        return this == ASIGNADO || this == EN_CAMINO || this == EN_TRASLADO;
    }
}
