package com.taxi.gestion.dto.response;

public record AdministradorHotelResponse(String id, String nombres, String apellidos,
                                         String email, String telefono, String rol,
                                         boolean activo, String hotelId) { }
