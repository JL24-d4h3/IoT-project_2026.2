package com.taxi.gestion.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TokensFirebaseAdminTest {

    @TempDir Path temporal;

    @Test
    void cargaRutaConfiguradaEnSpringSinDependerDelEntornoDelProceso() throws Exception {
        Path archivo = cuentaSintetica("proyecto-test");
        var adaptador = new TokensFirebaseAdmin(archivo.toString());
        var credenciales = assertInstanceOf(ServiceAccountCredentials.class,
                adaptador.cargarCredenciales("proyecto-test"));
        assertEquals("proyecto-test", credenciales.getProjectId());
    }

    @Test
    void rechazaCuentaDeOtroProyectoAntesDeCrearFirebaseApp() throws Exception {
        var adaptador = new TokensFirebaseAdmin(cuentaSintetica("otro-proyecto").toString());
        assertThrows(IOException.class, () -> adaptador.cargarCredenciales("proyecto-test"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(FalloAutenticacionAdmin.class,
                () -> adaptador.verificarUid("proyecto-test", "token")).getStatus());
    }

    @Test
    void archivoAusenteORutaRelativaFallaComoConfiguracionNoComoSesionInvalida() {
        for (String ruta : new String[]{temporal.resolve("ausente.json").toString(), "privado.json"}) {
            var adaptador = new TokensFirebaseAdmin(ruta);
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(FalloAutenticacionAdmin.class,
                    () -> adaptador.verificarUid("proyecto-test", "token")).getStatus());
        }
    }

    @Test
    void verificacionSiempreCompruebaRevocacionYUsuarioDeshabilitado() throws Exception {
        FirebaseAuth auth = mock(FirebaseAuth.class);
        FirebaseToken token = mock(FirebaseToken.class);
        when(token.getUid()).thenReturn("uid-cliente");
        when(auth.verifyIdToken("token", true)).thenReturn(token);
        TokensFirebaseAdmin adaptador = spy(new TokensFirebaseAdmin(""));
        doReturn(auth).when(adaptador).autenticador("proyecto-test");
        assertEquals("uid-cliente", adaptador.verificarUid("proyecto-test", "token"));
        verify(auth).verifyIdToken("token", true);
        verifyNoMoreInteractions(auth);
    }

    @Test
    void tokenRevocadoOUsuarioDeshabilitadoEs401() throws Exception {
        for (AuthErrorCode codigo : new AuthErrorCode[]{AuthErrorCode.REVOKED_ID_TOKEN,
                AuthErrorCode.USER_DISABLED, AuthErrorCode.EXPIRED_ID_TOKEN,
                AuthErrorCode.INVALID_ID_TOKEN, AuthErrorCode.USER_NOT_FOUND}) {
            FirebaseAuth auth = mock(FirebaseAuth.class);
            FirebaseAuthException fallo = mock(FirebaseAuthException.class);
            when(fallo.getAuthErrorCode()).thenReturn(codigo);
            when(auth.verifyIdToken("token", true)).thenThrow(fallo);
            TokensFirebaseAdmin adaptador = spy(new TokensFirebaseAdmin(""));
            doReturn(auth).when(adaptador).autenticador("proyecto-test");
            assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(FalloAutenticacionAdmin.class,
                    () -> adaptador.verificarUid("proyecto-test", "token")).getStatus());
        }
    }

    @Test
    void errorDelProveedorNoSeConfundeConTokenInvalido() throws Exception {
        FirebaseAuth auth = mock(FirebaseAuth.class);
        when(auth.verifyIdToken("token", true)).thenThrow(new IllegalStateException("detalle-privado"));
        TokensFirebaseAdmin adaptador = spy(new TokensFirebaseAdmin(""));
        doReturn(auth).when(adaptador).autenticador("proyecto-test");
        FalloAutenticacionAdmin fallo = assertThrows(FalloAutenticacionAdmin.class,
                () -> adaptador.verificarUid("proyecto-test", "token"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, fallo.getStatus());
        assertFalse(fallo.getMessage().contains("detalle-privado"));
    }

    private Path cuentaSintetica(String proyecto) throws Exception {
        // Clave efimera generada durante la prueba: no corresponde a ninguna cuenta real.
        KeyPairGenerator generador = KeyPairGenerator.getInstance("RSA");
        generador.initialize(2048);
        String pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, new byte[]{'\n'})
                .encodeToString(generador.generateKeyPair().getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
        Path archivo = temporal.resolve(proyecto + ".json");
        Files.writeString(archivo, new ObjectMapper().writeValueAsString(Map.of(
                "type", "service_account", "project_id", proyecto,
                "client_id", "123456789", "client_email", "prueba@" + proyecto + ".iam.gserviceaccount.com",
                "private_key_id", "clave-sintetica", "private_key", pem,
                "token_uri", "https://oauth2.googleapis.com/token")));
        return archivo;
    }
}
