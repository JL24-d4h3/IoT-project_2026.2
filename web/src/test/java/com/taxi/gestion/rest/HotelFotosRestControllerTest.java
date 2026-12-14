package com.taxi.gestion.rest;

import com.taxi.gestion.config.SecurityConfig;
import com.taxi.gestion.dto.response.FotoHotelResponse;
import com.taxi.gestion.exception.*;
import com.taxi.gestion.security.*;
import com.taxi.gestion.service.FotosHotelService;
import com.taxi.gestion.storage.FotosLocalWebConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import java.util.List;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = HotelFotosRestController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = FotosLocalWebConfig.class),
        properties = {"app.admin.usuario=web-test", "app.admin.password=Solo-Prueba-Local1"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class HotelFotosRestControllerTest {
    private static final String RUTA = "/api/hoteles/hotel-1/fotos", ID = "123e4567-e89b-12d3-a456-426614174000";
    @Autowired MockMvc mvc;
    @MockBean FotosHotelService servicio;
    @MockBean JwtService jwt;
    @MockBean VerificadorSuperadminFirebase superadmins;
    @MockBean VerificadorClienteFirebase firebase;
    private MockMultipartFile archivo() { return new MockMultipartFile("archivo", "foto.jpg", "image/jpeg", new byte[]{1, 2, 3}); }

    @Test void sinTokenNiSesionWebSePuedeSubir() throws Exception {
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID)).andExpect(status().isUnauthorized());
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID).with(user("web-test").roles("SUPERADMIN")))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(servicio, jwt, firebase, superadmins);
    }
    @Test void tokenInvalidoOTaxistaNoLlegaAlServicio() throws Exception {
        when(firebase.verificar("invalido")).thenThrow(FalloAutenticacionAdmin.noAutenticado());
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID).header("Authorization", "Bearer invalido"))
                .andExpect(status().isUnauthorized()).andExpect(header().string("WWW-Authenticate", "Bearer"));
        verifyNoInteractions(servicio, jwt, superadmins);
    }
    @Test void noUsaAllowlistSuperadminYConfirmaFotosDelHotel() throws Exception {
        String url = "https://res.cloudinary.com/demo/image/upload/v1/hotel.jpg";
        when(firebase.verificar("valido")).thenReturn("admin-1");
        when(servicio.subir(eq("admin-1"), eq("hotel-1"), eq(ID), any())).thenReturn(new FotoHotelResponse("hotel-1", ID, url, List.of(url)));
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID).header("Authorization", "Bearer valido"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.hotelId").value("hotel-1")).andExpect(jsonPath("$.solicitudId").value(ID))
                .andExpect(jsonPath("$.url").value(url)).andExpect(jsonPath("$.fotos[0]").value(url))
                .andExpect(jsonPath("$.apiSecret").doesNotExist());
        verifyNoInteractions(superadmins, jwt);
    }
    @Test void asignacionAjenaEs403YLlenoEs409() throws Exception {
        when(firebase.verificar("valido")).thenReturn("admin-1");
        when(servicio.subir(anyString(), anyString(), anyString(), any())).thenThrow(new AccesoNoAutorizadoException("Asignacion ajena"));
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID).header("Authorization", "Bearer valido"))
                .andExpect(status().isForbidden());
        doThrow(FotosHotelService.maximo()).when(servicio).subir(anyString(), anyString(), anyString(), any());
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID).header("Authorization", "Bearer valido"))
                .andExpect(status().isConflict());
    }
    @Test void proveedorIndisponibleNoFiltraDetallesNiFingeUnaUrl() throws Exception {
        when(firebase.verificar("valido")).thenReturn("admin-1");
        when(servicio.subir(anyString(), anyString(), anyString(), any())).thenThrow(new FotoHotelNoDisponibleException());
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID).header("Authorization", "Bearer valido"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.url").doesNotExist())
                .andExpect(jsonPath("$.mensaje").value(new FotoHotelNoDisponibleException().getMessage()));
    }
    @Test void faltaArchivoEs400AntesDeProcesarLaSubida() throws Exception {
        when(firebase.verificar("valido")).thenReturn("admin-1");
        mvc.perform(multipart(RUTA).param("solicitudId", ID).header("Authorization", "Bearer valido"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(servicio);
    }
}
