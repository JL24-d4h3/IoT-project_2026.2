package com.taxi.gestion.service;

import com.taxi.gestion.dto.response.FotoHotelResponse;
import java.util.List;
import java.util.Map;

public interface FotosHotelGateway {
    List<String> verificarAsignacion(String uid, String hotelId);
    Map<String, Object> buscarOperacion(String id);
    Map<String, Object> reservarOperacion(String id, Map<String, Object> datos);
    FotoHotelResponse confirmar(String id, Map<String, Object> operacion, String url);
}
