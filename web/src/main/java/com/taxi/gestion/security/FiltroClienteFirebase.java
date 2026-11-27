package com.taxi.gestion.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/** Solo protege la cancelacion del cliente; no acepta el JWT de los taxistas ni la sesion web. */
public class FiltroClienteFirebase extends OncePerRequestFilter {

    private final VerificadorClienteFirebase verificador;
    private final ObjectMapper json;

    public FiltroClienteFirebase(VerificadorClienteFirebase verificador, ObjectMapper json) {
        this.verificador = verificador;
        this.json = json;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        String header = request.getHeader("Authorization");
        String uid;
        try {
            if (header == null || !header.startsWith("Bearer ") || header.substring(7).isBlank()) {
                throw FalloAutenticacionAdmin.noAutenticado();
            }
            uid = verificador.verificar(header.substring(7));
            if (uid == null || uid.isBlank()) throw FalloAutenticacionAdmin.noAutenticado();
        } catch (FalloAutenticacionAdmin fallo) {
            SecurityContextHolder.clearContext();
            FiltroSuperadminFirebase.responder(json, request, response, fallo.getStatus(),
                    fallo.getStatus() == HttpStatus.SERVICE_UNAVAILABLE
                            ? "La verificacion de tu cuenta no esta disponible"
                            : "Inicia sesion de nuevo para cancelar el taxi");
            return;
        }
        var contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(new UsernamePasswordAuthenticationToken(
                uid, null, List.of(new SimpleGrantedAuthority("ROLE_CLIENTE_FIREBASE"))));
        SecurityContextHolder.setContext(contexto);
        chain.doFilter(request, response);
    }
}
