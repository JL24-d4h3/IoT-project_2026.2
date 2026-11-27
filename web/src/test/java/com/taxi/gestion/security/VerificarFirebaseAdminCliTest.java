package com.taxi.gestion.security;

import com.google.firebase.ErrorCode;
import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.UserRecord;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VerificarFirebaseAdminCliTest {

    private final TokensFirebaseAdmin adaptador = mock(TokensFirebaseAdmin.class);
    private final FirebaseAuth auth = mock(FirebaseAuth.class);

    @Test
    void faltaDeConfiguracionNoInicializaFirebase() {
        for (String clave : entorno().keySet()) {
            Map<String, String> incompleto = new HashMap<>(entorno());
            incompleto.remove(clave);
            assertEquals(2, VerificarFirebaseAdminCli.verificar(incompleto, archivo -> {
                fail("No debe inicializar Firebase con configuracion incompleta");
                return adaptador;
            }));
        }
        verifyNoInteractions(adaptador, auth);
    }

    @Test
    void rutaRelativaOAllowlistVaciaSonConfiguracionInvalida() {
        Map<String, String> configuracion = new HashMap<>(entorno());
        configuracion.put("GOOGLE_APPLICATION_CREDENTIALS", "credenciales.json");
        assertEquals(2, VerificarFirebaseAdminCli.verificar(configuracion, archivo -> adaptador));
        configuracion = new HashMap<>(entorno());
        configuracion.put("FIREBASE_SUPERADMIN_UIDS", "uid-1,,uid-2");
        assertEquals(2, VerificarFirebaseAdminCli.verificar(configuracion, archivo -> adaptador));
        verifyNoInteractions(adaptador, auth);
    }

    @Test
    void consultaTodosLosUidUnaVezSinModificarUsuariosYCierraElAdaptador() throws Exception {
        when(adaptador.autenticador("proyecto-test")).thenReturn(auth);
        UserRecord usuario = mock(UserRecord.class);
        when(auth.getUser("uid-1")).thenReturn(usuario);
        when(auth.getUser("uid-2")).thenReturn(usuario);
        assertEquals(0, VerificarFirebaseAdminCli.verificar(entorno(), archivo -> adaptador));
        verify(auth).getUser("uid-1");
        verify(auth).getUser("uid-2");
        verifyNoMoreInteractions(auth);
        verify(adaptador).cerrar();
    }

    @Test
    void usuarioDeshabilitadoONoEncontradoEsCodigoCuatro() throws Exception {
        when(adaptador.autenticador("proyecto-test")).thenReturn(auth);
        UserRecord usuario = mock(UserRecord.class);
        when(usuario.isDisabled()).thenReturn(true);
        when(auth.getUser("uid-1")).thenReturn(usuario);
        assertEquals(4, VerificarFirebaseAdminCli.verificar(entorno(), archivo -> adaptador));
        FirebaseAuthException fallo = mock(FirebaseAuthException.class);
        when(fallo.getAuthErrorCode()).thenReturn(AuthErrorCode.USER_NOT_FOUND);
        when(auth.getUser("uid-1")).thenThrow(fallo);
        assertEquals(4, VerificarFirebaseAdminCli.verificar(entorno(), archivo -> adaptador));
    }

    @Test
    void permisosDenegadosNoSeConfundenConUsuarioInexistente() throws Exception {
        when(adaptador.autenticador("proyecto-test")).thenReturn(auth);
        FirebaseAuthException fallo = mock(FirebaseAuthException.class);
        when(fallo.getErrorCode()).thenReturn(ErrorCode.PERMISSION_DENIED);
        when(auth.getUser("uid-1")).thenThrow(fallo);
        assertEquals(3, VerificarFirebaseAdminCli.verificar(entorno(), archivo -> adaptador));
        verify(adaptador).cerrar();
    }

    @Test
    void archivoNoLegibleEsConfiguracionYFallosNoFiltranDetalles() throws Exception {
        when(adaptador.autenticador("proyecto-test")).thenThrow(new IOException("detalle-privado"));
        int codigo = VerificarFirebaseAdminCli.verificar(entorno(), archivo -> adaptador);
        assertEquals(2, codigo);
        assertFalse(VerificarFirebaseAdminCli.mensaje(codigo).contains("detalle-privado"));
        verify(adaptador).cerrar();
    }

    @Test
    void erroresDeRedDanCodigoCincoYSiempreCierranElAdaptador() throws Exception {
        when(adaptador.autenticador("proyecto-test")).thenReturn(auth);
        when(auth.getUser("uid-1")).thenThrow(mock(FirebaseAuthException.class));
        assertEquals(5, VerificarFirebaseAdminCli.verificar(entorno(), archivo -> adaptador));
        verify(adaptador).cerrar();
    }

    private Map<String, String> entorno() {
        return Map.of("FIREBASE_PROJECT_ID", "proyecto-test",
                "FIREBASE_SUPERADMIN_UIDS", "uid-1, uid-2,uid-1",
                "GOOGLE_APPLICATION_CREDENTIALS", Path.of(System.getProperty("java.io.tmpdir"),
                        "firebase-cli-sintetico.json").toAbsolutePath().toString());
    }
}
