package com.taxi.gestion.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Identifica al propietario de una solicitud sin concederle permisos administrativos. */
@Component
public class VerificadorClienteFirebase {

    private final String proyecto;
    private final TokensFirebaseAdmin tokens;

    public VerificadorClienteFirebase(@Value("${FIREBASE_PROJECT_ID:}") String proyecto,
                                     TokensFirebaseAdmin tokens) {
        this.proyecto = proyecto == null ? "" : proyecto.trim();
        this.tokens = tokens;
    }

    public String verificar(String token) {
        if (proyecto.isEmpty()) throw FalloAutenticacionAdmin.noDisponible();
        if (token == null || token.isBlank()) throw FalloAutenticacionAdmin.noAutenticado();
        String uid = tokens.verificarUid(proyecto, token);
        if (uid == null || uid.isBlank()) throw FalloAutenticacionAdmin.noAutenticado();
        return uid;
    }
}
