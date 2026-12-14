package com.taxi.gestion.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Intenta autenticar un ID token Firebase sin bloquear la petición. Se usa en
 * la cadena mixta de lectura: si el token es del conductor, el filtro JWT ya
 * dejó la autenticación puesta y este filtro no la pisa.
 */
public final class FiltroClienteFirebaseOpcional extends OncePerRequestFilter {

    private final VerificadorClienteFirebase tokens;

    public FiltroClienteFirebaseOpcional(VerificadorClienteFirebase tokens) {
        this.tokens = tokens;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                String uid = tokens.verificar(header.substring(7));
                if (uid != null && !uid.isBlank()) {
                    var contexto = SecurityContextHolder.createEmptyContext();
                    contexto.setAuthentication(new UsernamePasswordAuthenticationToken(uid, null,
                            List.of(new SimpleGrantedAuthority("ROLE_CLIENTE_FIREBASE"))));
                    SecurityContextHolder.setContext(contexto);
                }
            } catch (FalloAutenticacionAdmin ignorado) {
                // El JWT del conductor ya pudo autenticar; se deja pasar.
            }
        }
        chain.doFilter(request, response);
    }
}
