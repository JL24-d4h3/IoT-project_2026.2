package com.taxi.gestion.rest;

import com.taxi.gestion.config.SecurityConfig;
import com.taxi.gestion.dto.response.FotoClienteResponse;
import com.taxi.gestion.exception.*;
import com.taxi.gestion.security.*;
import com.taxi.gestion.service.FotoClienteService;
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
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = ClienteFotoRestController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = FotosLocalWebConfig.class),
        properties = {"app.admin.usuario=web-test", "app.admin.password=Solo-Prueba-Local1"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class ClienteFotoRestControllerTest {
    private static final String RUTA = "/api/clientes/me/foto";
    private static final String ID = "123e4567-e89b-12d3-a456-426614174000";
    @Autowired MockMvc mvc;
    @MockBean FotoClienteService servicio;
    @MockBean JwtService jwt;
    @MockBean VerificadorSuperadminFirebase superadmins;
    @MockBean VerificadorClienteFirebase firebase;
    private MockMultipartFile archivo() { return new MockMultipartFile("archivo", "foto.jpg", "image/jpeg", new byte[]{1, 2, 3}); }

    @Test void rechazaPeticionesSinTokenYLaSesionWebNoLoSustituye() throws Exception {
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID)).andExpect(status().isUnauthorized());
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID).with(user("web-test").roles("SUPERADMIN")))
                .andExpect(status().isUnauthorized());
        when(firebase.verificar("jwt-taxista")).thenThrow(FalloAutenticacionAdmin.noAutenticado());
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID).header("Authorization", "Bearer jwt-taxista"))
                .andExpect(status().isUnauthorized()).andExpect(header().string("WWW-Authenticate", "Bearer"));
        verifyNoInteractions(servicio, jwt, superadmins);
    }
    @Test void usaElUidDelTokenAunqueSeEnvieOtroComoParametro() throws Exception {
        String url = "https://res.cloudinary.com/demo/image/upload/v1/cliente.jpg";
        when(firebase.verificar("valido")).thenReturn("cliente-1");
        when(servicio.subir(eq("cliente-1"), eq(ID), any())).thenReturn(new FotoClienteResponse("cliente-1", ID, url));
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID).param("usuarioId", "ajeno")
                        .header("Authorization", "Bearer valido"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.usuarioId").value("cliente-1")).andExpect(jsonPath("$.solicitudId").value(ID))
                .andExpect(jsonPath("$.url").value(url)).andExpect(jsonPath("$.apiSecret").doesNotExist());
        verify(servicio).subir(eq("cliente-1"), eq(ID), any());
        verifyNoInteractions(jwt, superadmins);
    }
    @Test void perfilInactivoEs403EImagenDistintaEs409() throws Exception {
        when(firebase.verificar("valido")).thenReturn("cliente-1");
        when(servicio.subir(anyString(), anyString(), any())).thenThrow(new AccesoNoAutorizadoException("Cuenta inactiva"));
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID).header("Authorization", "Bearer valido"))
                .andExpect(status().isForbidden());
        doThrow(new ConflictoEstadoException("Imagen diferente")).when(servicio).subir(anyString(), anyString(), any());
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID).header("Authorization", "Bearer valido"))
                .andExpect(status().isConflict());
    }
    @Test void falloProveedorNoDevuelveUrlYFaltaDeArchivoEs400() throws Exception {
        when(firebase.verificar("valido")).thenReturn("cliente-1");
        when(servicio.subir(anyString(), anyString(), any())).thenThrow(new FotoHotelNoDisponibleException());
        mvc.perform(multipart(RUTA).file(archivo()).param("solicitudId", ID).header("Authorization", "Bearer valido"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.url").doesNotExist());
        mvc.perform(multipart(RUTA).param("solicitudId", ID).header("Authorization", "Bearer valido"))
                .andExpect(status().isBadRequest());
    }
}
