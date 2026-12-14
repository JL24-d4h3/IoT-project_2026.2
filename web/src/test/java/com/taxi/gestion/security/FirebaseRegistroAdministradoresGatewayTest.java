package com.taxi.gestion.security;

import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.UserRecord;
import com.taxi.gestion.exception.ConflictoEstadoException;
import com.taxi.gestion.exception.RecursoDuplicadoException;
import com.taxi.gestion.exception.RegistroAdministradorNoDisponibleException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FirebaseRegistroAdministradoresGatewayTest {
    private final FirebaseAuth auth = mock(FirebaseAuth.class);
    private final TokensFirebaseAdmin tokens = mock(TokensFirebaseAdmin.class);

    private FirebaseRegistroAdministradoresGateway gateway() throws Exception {
        when(tokens.autenticador("proyecto-test")).thenReturn(auth);
        return new FirebaseRegistroAdministradoresGateway(tokens, "proyecto-test");
    }
    private UserRecord cuenta(Map<String, Object> claims, boolean disabled) {
        UserRecord actual = mock(UserRecord.class);
        when(actual.getUid()).thenReturn("uid"); when(actual.getEmail()).thenReturn("ana@example.test");
        when(actual.getDisplayName()).thenReturn("Ana Perez"); when(actual.isDisabled()).thenReturn(disabled);
        when(actual.getCustomClaims()).thenReturn(claims); return actual;
    }

    @Test void cuentaCompletadaNoSeReactivaNiSeReseteanSusMarcadores() throws Exception {
        var actual = cuenta(Map.of("altaAdminHotelSolicitud", "solicitud",
                "altaAdminHotelActor", "sa", "altaAdminHotelCompleta", true), true);
        when(auth.getUser("uid")).thenReturn(actual);
        var adapter = gateway();
        assertTrue(adapter.asociarCuenta("uid", "solicitud", "sa").altaCompleta());
        assertTrue(adapter.activarCuenta("uid", "solicitud", "sa").deshabilitada());
        verify(auth, never()).setCustomUserClaims(anyString(), anyMap());
        verify(auth, never()).updateUser(any());
    }

    @Test void cuentaDeOtroActorNoSeAsociaNiActiva() throws Exception {
        var actual = cuenta(Map.of("altaAdminHotelSolicitud", "solicitud", "altaAdminHotelActor", "otro"), true);
        when(auth.getUser("uid")).thenReturn(actual);
        var adapter = gateway();
        assertThrows(ConflictoEstadoException.class, () -> adapter.asociarCuenta("uid", "solicitud", "sa"));
        assertThrows(ConflictoEstadoException.class, () -> adapter.activarCuenta("uid", "solicitud", "sa"));
        verify(auth, never()).setCustomUserClaims(anyString(), anyMap());
        verify(auth, never()).updateUser(any());
    }

    @Test void asociarConservaClaimsAjenosSinCrearRolDeSuperadministrador() throws Exception {
        var actual = cuenta(Map.of("datoAnterior", "conservar"), true);
        when(auth.getUser("uid")).thenReturn(actual);
        gateway().asociarCuenta("uid", "solicitud", "sa");
        verify(auth).setCustomUserClaims(eq("uid"), argThat(claims -> "conservar".equals(claims.get("datoAnterior"))
                && "solicitud".equals(claims.get("altaAdminHotelSolicitud"))
                && Boolean.FALSE.equals(claims.get("altaAdminHotelCompleta")) && !claims.containsKey("rol")));
    }

    @Test void correoExistenteEsConflictoYFalloDePermisosNoExponeRespuestaDelProveedor() throws Exception {
        FirebaseAuthException error = mock(FirebaseAuthException.class);
        when(error.getAuthErrorCode()).thenReturn(AuthErrorCode.EMAIL_ALREADY_EXISTS);
        when(auth.createUser(any())).thenThrow(error);
        var adapter = gateway();
        assertThrows(RecursoDuplicadoException.class, () -> adapter.crearCuenta("uid", "Ana Perez", "ana@example.test", "Solo-Prueba-Local1"));
        when(error.getAuthErrorCode()).thenReturn(null);
        when(error.getErrorCode()).thenReturn(com.google.firebase.ErrorCode.PERMISSION_DENIED);
        assertThrows(RegistroAdministradorNoDisponibleException.class,
                () -> adapter.crearCuenta("uid", "Ana Perez", "ana@example.test", "Solo-Prueba-Local1"));
        verify(auth, never()).deleteUser(anyString());
    }
}
