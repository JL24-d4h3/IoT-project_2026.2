package com.taxi.gestion.security;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.cloud.FirestoreClient;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Adaptador lazy: arrancar la web no exige credenciales ni llamadas a Firebase. */
@Component
public class TokensFirebaseAdmin {

    private final String archivoCredenciales;
    private FirebaseApp app;
    private FirebaseAuth auth;
    private String proyectoInicializado;

    public TokensFirebaseAdmin(
            @Value("${GOOGLE_APPLICATION_CREDENTIALS:}") String archivoCredenciales) {
        this.archivoCredenciales = archivoCredenciales == null ? "" : archivoCredenciales.trim();
    }

    public String verificarUid(String proyecto, String token) {
        final FirebaseAuth autenticador;
        try {
            autenticador = autenticador(proyecto);
        } catch (IOException | RuntimeException fallo) {
            // Un fallo de ADC/configuracion es del servidor, no de la sesion Android.
            throw FalloAutenticacionAdmin.noDisponible();
        }
        try {
            // true consulta revocacion y usuario deshabilitado; no basta la firma del JWT.
            return autenticador.verifyIdToken(token, true).getUid();
        } catch (FirebaseAuthException fallo) {
            if (fallo.getAuthErrorCode() != null) {
                switch (fallo.getAuthErrorCode().name()) {
                    case "INVALID_ID_TOKEN", "EXPIRED_ID_TOKEN", "REVOKED_ID_TOKEN",
                            "USER_DISABLED", "USER_NOT_FOUND" ->
                            throw FalloAutenticacionAdmin.noAutenticado();
                    default -> { /* Red, certificados o permisos del servidor: 503. */ }
                }
            }
            throw FalloAutenticacionAdmin.noDisponible();
        } catch (IllegalArgumentException fallo) {
            throw FalloAutenticacionAdmin.noAutenticado();
        } catch (RuntimeException fallo) {
            throw FalloAutenticacionAdmin.noDisponible();
        }
    }

    synchronized FirebaseAuth autenticador(String proyecto) throws IOException {
        if (auth != null && !proyecto.equals(proyectoInicializado)) {
            throw new IOException("El proyecto Firebase no coincide con la configuracion inicial");
        }
        if (auth == null) {
            FirebaseOptions opciones = FirebaseOptions.builder()
                    .setProjectId(proyecto)
                    .setCredentials(cargarCredenciales(proyecto))
                    .build();
            app = FirebaseApp.initializeApp(opciones,
                    "taxistas-superadmin-" + UUID.randomUUID());
            auth = FirebaseAuth.getInstance(app);
            proyectoInicializado = proyecto;
        }
        return auth;
    }

    GoogleCredentials cargarCredenciales(String proyecto) throws IOException {
        // .env se carga como propiedades Spring y no modifica System.getenv().
        // Leer esta propiedad explicitamente permite usar tambien esa configuracion.
        if (archivoCredenciales.isEmpty()) return GoogleCredentials.getApplicationDefault();
        Path archivo = Path.of(archivoCredenciales);
        if (!archivo.isAbsolute()) {
            throw new IOException("La ruta de credenciales Firebase debe ser absoluta");
        }
        try (var entrada = Files.newInputStream(archivo)) {
            ServiceAccountCredentials credenciales = ServiceAccountCredentials.fromStream(entrada);
            if (!proyecto.equals(credenciales.getProjectId())) {
                throw new IOException("La cuenta de servicio pertenece a otro proyecto Firebase");
            }
            return credenciales;
        }
    }

    synchronized Firestore firestore(String proyecto) throws IOException {
        autenticador(proyecto);
        return FirestoreClient.getFirestore(app);
    }

    @PreDestroy
    synchronized void cerrar() {
        if (app != null) {
            app.delete();
            app = null;
            auth = null;
            proyectoInicializado = null;
        }
    }
}
