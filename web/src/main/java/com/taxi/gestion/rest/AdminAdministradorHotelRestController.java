package com.taxi.gestion.rest;

import com.taxi.gestion.dto.request.RegistrarAdministradorRequest;
import com.taxi.gestion.dto.response.AdministradorHotelResponse;
import com.taxi.gestion.exception.AccesoNoAutorizadoException;
import com.taxi.gestion.service.RegistroAdministradoresService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value = "/api/admin/administradores-hoteles", produces = "application/json")
@SecurityRequirement(name = "firebaseAdminAuth")
public class AdminAdministradorHotelRestController {
    private final RegistroAdministradoresService servicio;
    public AdminAdministradorHotelRestController(RegistroAdministradoresService servicio) { this.servicio = servicio; }

    @PostMapping(consumes = "application/json")
    @ResponseStatus(HttpStatus.CREATED)
    public AdministradorHotelResponse registrar(@Valid @RequestBody RegistrarAdministradorRequest request,
                                               Authentication autenticacion) {
        if (autenticacion == null || !autenticacion.isAuthenticated()
                || autenticacion.getAuthorities().stream().noneMatch(rol -> "ROLE_SUPERADMIN".equals(rol.getAuthority()))
                || !autenticacion.getName().startsWith("firebase:") || autenticacion.getName().length() <= 9)
            throw new AccesoNoAutorizadoException("Se requiere un superadministrador autenticado");
        return servicio.registrar(request, autenticacion.getName().substring(9));
    }
}
