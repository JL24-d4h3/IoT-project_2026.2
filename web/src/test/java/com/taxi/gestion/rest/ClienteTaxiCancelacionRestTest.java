package com.taxi.gestion.rest;

import com.taxi.gestion.config.SecurityConfig;
import com.taxi.gestion.domain.ServicioTaxi;
import com.taxi.gestion.domain.enums.EstadoServicio;
import com.taxi.gestion.exception.ConflictoEstadoException;
import com.taxi.gestion.exception.GlobalExceptionHandler;
import com.taxi.gestion.mapper.ServicioMapper;
import com.taxi.gestion.security.FalloAutenticacionAdmin;
import com.taxi.gestion.security.JwtAuthenticationFilter;
import com.taxi.gestion.security.JwtService;
import com.taxi.gestion.security.SeguridadUtils;
import com.taxi.gestion.security.VerificadorClienteFirebase;
import com.taxi.gestion.security.VerificadorSuperadminFirebase;
import com.taxi.gestion.service.ServicioTaxiService;
import com.taxi.gestion.storage.FotosLocalWebConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = ServicioTaxiRestController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                classes = FotosLocalWebConfig.class), properties = {
        "app.admin.usuario=web-test", "app.admin.password=solo-prueba-local"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ServicioMapper.class,
        SeguridadUtils.class, GlobalExceptionHandler.class})
class ClienteTaxiCancelacionRestTest {

    private static final String RUTA = "/api/servicios/12/cancelar";

    @Autowired MockMvc mvc;
    @MockBean ServicioTaxiService servicio;
    @MockBean JwtService jwt;
    @MockBean VerificadorSuperadminFirebase administradores;
    @MockBean VerificadorClienteFirebase clientes;

    @Test
    void sinBearerEs401JsonSinModificarSolicitud() throws Exception {
        mvc.perform(put(RUTA)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
        verifyNoInteractions(servicio, clientes, administradores, jwt);
    }

    @Test
    void sesionWebNoSustituyeTokenDelCliente() throws Exception {
        mvc.perform(put(RUTA).with(user("web-test").roles("SUPERADMIN")))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(servicio, clientes, administradores, jwt);
    }

    @Test
    void jwtDeTaxistaOTokenRevocadoNoCancela() throws Exception {
        when(clientes.verificar("invalido")).thenThrow(FalloAutenticacionAdmin.noAutenticado());
        mvc.perform(put(RUTA).header("Authorization", "Bearer invalido"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(servicio, jwt, administradores);
    }

    @Test
    void firebaseNoConfiguradoEs503YNoFingeCancelacion() throws Exception {
        when(clientes.verificar("valido")).thenThrow(FalloAutenticacionAdmin.noDisponible());
        mvc.perform(put(RUTA).header("Authorization", "Bearer valido"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.mensaje").value("La verificacion de tu cuenta no esta disponible"));
        verifyNoInteractions(servicio);
    }

    @Test
    void uidProcedeDelTokenSinAllowlistAdministrativaNiBodyCliente() throws Exception {
        when(clientes.verificar("valido")).thenReturn("cliente-1");
        when(servicio.cancelar(12L, "cliente-1")).thenReturn(ServicioTaxi.builder()
                .id(12L).clienteId("cliente-1").estado(EstadoServicio.CANCELADO)
                .codigoQr("NO-DEBE-SALIR").build());
        mvc.perform(put(RUTA).header("Authorization", "Bearer valido"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CANCELADO"))
                .andExpect(jsonPath("$.codigoQr").isEmpty())
                .andExpect(header().string("Cache-Control", "no-store"));
        verify(servicio).cancelar(12L, "cliente-1");
        verifyNoInteractions(administradores, jwt);
    }

    @Test
    void aceptacionConcurrenteSeDevuelveComo409() throws Exception {
        when(clientes.verificar("valido")).thenReturn("cliente-1");
        when(servicio.cancelar(12L, "cliente-1"))
                .thenThrow(new ConflictoEstadoException("El taxi ya fue asignado"));
        mvc.perform(put(RUTA).header("Authorization", "Bearer valido"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));
        verify(servicio, times(1)).cancelar(12L, "cliente-1");
    }

    @Test
    void lecturaPublicaExistenteNoPideTokenCliente() throws Exception {
        when(servicio.obtener(12L)).thenReturn(ServicioTaxi.builder()
                .id(12L).estado(EstadoServicio.SOLICITADO).build());
        mvc.perform(get("/api/servicios/12")).andExpect(status().isOk());
        verifyNoInteractions(clientes, administradores);
    }
}
