package com.taxi.gestion.rest;

import com.taxi.gestion.dto.response.FotoClienteResponse;
import com.taxi.gestion.exception.AccesoNoAutorizadoException;
import com.taxi.gestion.service.FotoClienteService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(value = "/api/clientes/me/foto", produces = MediaType.APPLICATION_JSON_VALUE)
@SecurityRequirement(name = "firebaseClienteAuth")
public final class ClienteFotoRestController {
    private final FotoClienteService servicio;
    public ClienteFotoRestController(FotoClienteService servicio) { this.servicio = servicio; }
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public FotoClienteResponse subir(@RequestParam String solicitudId, @RequestPart("archivo") MultipartFile archivo,
                                     Authentication autenticacion) {
        if (autenticacion == null || !autenticacion.isAuthenticated()
                || autenticacion.getAuthorities().stream().noneMatch(rol -> "ROLE_FOTO_CLIENTE_FIREBASE".equals(rol.getAuthority()))
                || !(autenticacion.getPrincipal() instanceof String uid) || uid.isBlank())
            throw new AccesoNoAutorizadoException("Inicia sesion para completar tu fotografia de registro");
        return servicio.subir(uid, solicitudId, archivo);
    }
}
