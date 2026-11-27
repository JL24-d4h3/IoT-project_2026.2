package com.taxi.gestion.dto.response;

import java.util.List;

public record FotoHabitacionResponse(String hotelId, String habitacionId, String solicitudId, String url, List<String> fotos) {
    public FotoHabitacionResponse { fotos = List.copyOf(fotos); }
}
