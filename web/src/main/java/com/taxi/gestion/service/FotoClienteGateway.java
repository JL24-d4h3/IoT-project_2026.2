package com.taxi.gestion.service;

import com.taxi.gestion.dto.response.FotoClienteResponse;
import java.util.Map;

public interface FotoClienteGateway {
    Map<String, Object> verificarCliente(String uid, String solicitudId);
    Map<String, Object> buscarOperacion(String id);
    Map<String, Object> reservarOperacion(String id, Map<String, Object> datos);
    FotoClienteResponse confirmar(String id, Map<String, Object> operacion, String url);
}
