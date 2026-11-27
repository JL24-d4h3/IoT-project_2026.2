package com.taxi.gestion.security;

import com.google.api.client.http.ByteArrayContent;
import com.google.api.client.http.GenericUrl;
import com.google.api.client.http.HttpResponse;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.List;
import java.util.Map;

/** Consulta IAM efectiva de la cuenta de servicio sin crear usuarios ni documentos. */
public final class VerificarPermisosAltaCli {
    static final List<String> REQUERIDOS = List.of("firebaseauth.users.get", "firebaseauth.users.create",
            "firebaseauth.users.update", "datastore.entities.get", "datastore.entities.create", "datastore.entities.update");
    private VerificarPermisosAltaCli() { }

    public static void main(String[] args) {
        int codigo = 2;
        try {
            String proyecto = System.getenv("FIREBASE_PROJECT_ID");
            String archivo = System.getenv("GOOGLE_APPLICATION_CREDENTIALS");
            if (args.length != 0 || proyecto == null || !proyecto.matches("[a-z][a-z0-9-]{4,61}[a-z0-9]")
                    || archivo == null || archivo.isBlank()) throw new IllegalArgumentException();
            var credenciales = new TokensFirebaseAdmin(archivo).cargarCredenciales(proyecto)
                    .createScoped(List.of("https://www.googleapis.com/auth/cloud-platform"));
            var fabrica = new NetHttpTransport().createRequestFactory(new HttpCredentialsAdapter(credenciales));
            var peticion = fabrica.buildPostRequest(new GenericUrl(
                            "https://cloudresourcemanager.googleapis.com/v1/projects/" + proyecto + ":testIamPermissions"),
                    ByteArrayContent.fromString("application/json", new Gson().toJson(Map.of("permissions", REQUERIDOS))));
            peticion.setConnectTimeout(15000).setReadTimeout(15000).setLoggingEnabled(false);
            HttpResponse respuesta = peticion.execute();
            List<String> faltantes;
            try { faltantes = faltantes(JsonParser.parseString(respuesta.parseAsString()).getAsJsonObject()); }
            finally { respuesta.disconnect(); }
            if (faltantes.isEmpty()) {
                System.out.println("Permisos de alta verificados: Authentication y Firestore disponibles.");
                codigo = 0;
            } else {
                System.out.println("Faltan permisos de alta: " + String.join(", ", faltantes));
                codigo = 3;
            }
        } catch (Exception fallo) {
            System.out.println("No se pudieron confirmar los permisos de alta. Revisar credencial, proyecto y acceso a IAM.");
        }
        System.exit(codigo);
    }

    static List<String> faltantes(JsonObject respuesta) {
        var otorgados = respuesta.has("permissions") && respuesta.get("permissions").isJsonArray()
                ? respuesta.getAsJsonArray("permissions").asList().stream()
                    .filter(valor -> valor.isJsonPrimitive() && valor.getAsJsonPrimitive().isString())
                    .map(valor -> valor.getAsString()).toList() : List.<String>of();
        return REQUERIDOS.stream().filter(permiso -> !otorgados.contains(permiso)).toList();
    }
}
