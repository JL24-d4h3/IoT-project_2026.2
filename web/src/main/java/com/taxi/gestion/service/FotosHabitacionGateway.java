package com.taxi.gestion.service;

import com.taxi.gestion.dto.response.FotoHabitacionResponse;
import java.util.List;
import java.util.Map;

public interface FotosHabitacionGateway {
    List<String> verificarHabitacion(String uid, String hotelId, String habitacionId);
    Map<String, Object> buscarOperacionHabitacion(String id);
    Map<String, Object> reservarOperacionHabitacion(String id, Map<String, Object> datos);
    FotoHabitacionResponse confirmarHabitacion(String id, Map<String, Object> operacion, String url);
}
