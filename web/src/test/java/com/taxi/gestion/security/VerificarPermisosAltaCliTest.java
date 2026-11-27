package com.taxi.gestion.security;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VerificarPermisosAltaCliTest {
    @Test void exigeCreacionYActualizacionSinPedirBorrado() {
        JsonObject vacio = new JsonObject();
        assertEquals(6, VerificarPermisosAltaCli.faltantes(vacio).size());
        assertTrue(VerificarPermisosAltaCli.REQUERIDOS.contains("firebaseauth.users.create"));
        assertTrue(VerificarPermisosAltaCli.REQUERIDOS.contains("datastore.entities.update"));
        assertFalse(VerificarPermisosAltaCli.REQUERIDOS.stream().anyMatch(valor -> valor.endsWith(".delete")));
    }
    @Test void respuestaSoloConLecturaAunNoConfirmaElAlta() {
        JsonObject respuesta = new JsonObject();
        var permisos = new com.google.gson.JsonArray();
        permisos.add("firebaseauth.users.get"); permisos.add("datastore.entities.get");
        respuesta.add("permissions", permisos);
        assertEquals(4, VerificarPermisosAltaCli.faltantes(respuesta).size());
        VerificarPermisosAltaCli.REQUERIDOS.forEach(permisos::add);
        assertTrue(VerificarPermisosAltaCli.faltantes(respuesta).isEmpty());
    }
}
