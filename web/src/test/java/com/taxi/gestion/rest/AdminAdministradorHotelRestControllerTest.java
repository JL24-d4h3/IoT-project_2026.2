package com.taxi.gestion.rest;

import com.taxi.gestion.config.SecurityConfig;
import com.taxi.gestion.dto.response.AdministradorHotelResponse;
import com.taxi.gestion.exception.GlobalExceptionHandler;
import com.taxi.gestion.exception.RegistroAdministradorNoDisponibleException;
import com.taxi.gestion.security.*;
import com.taxi.gestion.service.RegistroAdministradoresService;
import com.taxi.gestion.storage.FotosLocalWebConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = AdminAdministradorHotelRestController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = FotosLocalWebConfig.class),
        properties = {"app.admin.usuario=web-test", "app.admin.password=Solo-Prueba-Local1"})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class AdminAdministradorHotelRestControllerTest {
    private static final String RUTA = "/api/admin/administradores-hoteles";
    private static final String BODY = """
            {"solicitudId":"123e4567-e89b-12d3-a456-426614174000","nombres":"Ana","apellidos":"Perez",
             "email":"ana@example.test","telefono":"123456789","contrasena":"Solo-Prueba-Local1"}
            """;
    @Autowired MockMvc mvc;
    @MockBean RegistroAdministradoresService servicio;
    @MockBean JwtService jwt;
    @MockBean VerificadorSuperadminFirebase verificador;
    @MockBean VerificadorClienteFirebase clientes;

    @Test void niTokenAusenteNiSesionWebPermitenCrearAdministrador() throws Exception {
        mvc.perform(post(RUTA).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isUnauthorized());
        mvc.perform(post(RUTA).with(user("web-test").roles("SUPERADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isUnauthorized());
        verifyNoInteractions(servicio, verificador, jwt);
    }

    @Test void clienteAjenoOJwtDeTaxistaNoPuedeCrearCuentas() throws Exception {
        when(verificador.verificar("cliente")).thenThrow(FalloAutenticacionAdmin.noAutorizado());
        when(verificador.verificar("jwt-taxista")).thenThrow(FalloAutenticacionAdmin.noAutenticado());
        mvc.perform(post(RUTA).header("Authorization", "Bearer cliente")
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
        mvc.perform(post(RUTA).header("Authorization", "Bearer jwt-taxista")
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isUnauthorized());
        verifyNoInteractions(servicio, jwt);
    }

    @Test void autorizadoRegistraComoSuUidSinDevolverContrasena() throws Exception {
        when(verificador.verificar("valido")).thenReturn("sa-uid");
        when(servicio.registrar(any(), eq("sa-uid"))).thenReturn(new AdministradorHotelResponse(
                "adminhotel_123e4567e89b12d3a456426614174000", "Ana", "Perez", "ana@example.test", "123456789", "ADMIN_HOTEL", true, null));
        mvc.perform(post(RUTA).header("Authorization", "Bearer valido")
                .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.rol").value("ADMIN_HOTEL"))
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.contrasena").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        verify(servicio).registrar(argThat(request -> "Solo-Prueba-Local1".equals(request.getContrasena())), eq("sa-uid"));
    }

    @Test void datosInvalidosSeRechazanAntesDeConsultarFirebase() throws Exception {
        when(verificador.verificar("valido")).thenReturn("sa-uid");
        mvc.perform(post(RUTA).header("Authorization", "Bearer valido").contentType(MediaType.APPLICATION_JSON)
                .content(BODY.replace("Solo-Prueba-Local1", "corta")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erroresCampo.contrasena").exists());
        verifyNoInteractions(servicio);
    }

    @Test void falloDelProveedorNoFiltraDetallesYPermiteReintentarMismaSolicitud() throws Exception {
        when(verificador.verificar("valido")).thenReturn("sa-uid");
        when(servicio.registrar(any(), anyString())).thenThrow(new RegistroAdministradorNoDisponibleException());
        mvc.perform(post(RUTA).header("Authorization", "Bearer valido")
                .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.mensaje").value(new RegistroAdministradorNoDisponibleException().getMessage()));
    }
}
