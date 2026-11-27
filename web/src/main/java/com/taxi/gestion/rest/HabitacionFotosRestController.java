package com.taxi.gestion.rest;

import com.taxi.gestion.dto.response.FotoHabitacionResponse;
import com.taxi.gestion.exception.AccesoNoAutorizadoException;
import com.taxi.gestion.service.FotosHabitacionService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(value = "/api/hoteles/{hotelId}/habitaciones/{habitacionId}/fotos", produces = MediaType.APPLICATION_JSON_VALUE)
@SecurityRequirement(name = "firebaseClienteAuth")
public final class HabitacionFotosRestController {
    private final FotosHabitacionService servicio;
    public HabitacionFotosRestController(FotosHabitacionService servicio) { this.servicio = servicio; }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public FotoHabitacionResponse subir(@PathVariable String hotelId, @PathVariable String habitacionId,
            @RequestParam String solicitudId, @RequestPart("archivo") MultipartFile archivo, Authentication autenticacion) {
        if (autenticacion == null || !autenticacion.isAuthenticated()
                || autenticacion.getAuthorities().stream().noneMatch(rol -> "ROLE_FIREBASE_HOTEL".equals(rol.getAuthority()))
                || !(autenticacion.getPrincipal() instanceof String uid) || uid.isBlank())
            throw new AccesoNoAutorizadoException("Inicia sesion como administrador de hotel");
        return servicio.subir(uid, hotelId, habitacionId, solicitudId, archivo);
    }
}
