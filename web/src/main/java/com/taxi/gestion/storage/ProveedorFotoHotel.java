package com.taxi.gestion.storage;

public interface ProveedorFotoHotel {
    String publicId(String hotelHash, String solicitudId, String imagenSha256);
    default String publicIdCliente(String usuarioHash, String solicitudId, String imagenSha256) {
        return publicId("cliente-" + usuarioHash, solicitudId, imagenSha256);
    }
    String guardar(byte[] imagen, String publicId);
}
