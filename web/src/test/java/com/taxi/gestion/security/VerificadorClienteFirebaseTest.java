package com.taxi.gestion.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VerificadorClienteFirebaseTest {

    private final TokensFirebaseAdmin tokens = mock(TokensFirebaseAdmin.class);

    @Test
    void proyectoObligatorioYTokenAusenteNoInicializanFirebase() {
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(FalloAutenticacionAdmin.class,
                () -> new VerificadorClienteFirebase(" ", tokens).verificar("token")).getStatus());
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(FalloAutenticacionAdmin.class,
                () -> new VerificadorClienteFirebase("proyecto-test", tokens).verificar(" ")).getStatus());
        verifyNoInteractions(tokens);
    }

    @Test
    void clienteTieneUidVerificadoSinExigirAllowlistDeAdministradores() {
        when(tokens.verificarUid("proyecto-test", "token")).thenReturn("uid-cliente");
        assertEquals("uid-cliente", new VerificadorClienteFirebase(" proyecto-test ", tokens)
                .verificar("token"));
        verify(tokens).verificarUid("proyecto-test", "token");
    }
}
