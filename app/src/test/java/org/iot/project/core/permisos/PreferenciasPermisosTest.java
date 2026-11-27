package org.iot.project.core.permisos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

/** Prueba la persistencia y sus fallos sin abrir diálogos o cambiar permisos reales. */
public final class PreferenciasPermisosTest {
    private final Almacen almacen = new Almacen();
    private final Almacen legacy = new Almacen();

    @Test public void reservaSeGuardaSincronicamenteAntesDeMostrarElDialogo() {
        assertTrue(permisos().registrarPrimeraSolicitud(
                PreferenciasPermisos.Permiso.NOTIFICACIONES));

        assertEquals(1, almacen.escriturasSincronas);
        assertEquals(0, almacen.escriturasAsincronas);
        assertFalse(permisos().registrarPrimeraSolicitud(
                PreferenciasPermisos.Permiso.NOTIFICACIONES));
    }

    @Test public void rechazoPersisteEntreSesionesSinDependerDeLaCuenta() {
        permisos().registrarPrimeraSolicitud(PreferenciasPermisos.Permiso.NOTIFICACIONES);
        permisos().registrarResultado(PreferenciasPermisos.Permiso.NOTIFICACIONES, false);

        PreferenciasPermisos siguienteSesion = permisos();
        assertFalse(siguienteSesion.registrarPrimeraSolicitud(
                PreferenciasPermisos.Permiso.NOTIFICACIONES));
        assertFalse(siguienteSesion.fueSolicitado(PreferenciasPermisos.Permiso.CAMARA));
    }

    @Test public void revocacionPosteriorSeDetectaSinVolverAPedirAutomaticamente() {
        permisos().sincronizar(PreferenciasPermisos.Permiso.NOTIFICACIONES, true);

        PreferenciasPermisos siguienteSesion = permisos();
        assertEquals(PreferenciasPermisos.Estado.DENEGADO, siguienteSesion.sincronizar(
                PreferenciasPermisos.Permiso.NOTIFICACIONES, false));
        assertFalse(siguienteSesion.registrarPrimeraSolicitud(
                PreferenciasPermisos.Permiso.NOTIFICACIONES));
    }

    @Test public void falloDeDiscoNoAutorizaMostrarUnDialogoQueNoSePudoRecordar() {
        almacen.escrituraCorrecta = false;

        assertFalse(permisos().registrarPrimeraSolicitud(
                PreferenciasPermisos.Permiso.NOTIFICACIONES));
        assertEquals(1, almacen.escriturasSincronas);
    }

    @Test public void migracionDeRechazoAnteriorNoVuelveAAbrirElDialogo() {
        legacy.valores.put("chat_solicitado", true);

        assertFalse(permisos().registrarPrimeraSolicitud(
                PreferenciasPermisos.Permiso.NOTIFICACIONES));
        assertEquals(0, almacen.escriturasSincronas);
    }

    private PreferenciasPermisos permisos() {
        return new PreferenciasPermisos(almacen.preferencias, legacy.preferencias);
    }

    /** Doble de la interfaz de almacenamiento; commit puede fallar como en Android. */
    private static final class Almacen {
        final Map<String, Object> valores = new HashMap<>();
        boolean escrituraCorrecta = true;
        int escriturasSincronas;
        int escriturasAsincronas;
        final SharedPreferences preferencias = (SharedPreferences) Proxy.newProxyInstance(
                SharedPreferences.class.getClassLoader(), new Class<?>[]{SharedPreferences.class},
                (proxy, metodo, argumentos) -> {
                    switch (metodo.getName()) {
                        case "contains": return valores.containsKey(argumentos[0]);
                        case "getBoolean":
                        case "getString":
                            return valores.containsKey(argumentos[0])
                                    ? valores.get(argumentos[0]) : argumentos[1];
                        case "edit": return editor();
                        default: throw new UnsupportedOperationException(metodo.getName());
                    }
                });

        private SharedPreferences.Editor editor() {
            Map<String, Object> cambios = new HashMap<>();
            return (SharedPreferences.Editor) Proxy.newProxyInstance(
                    SharedPreferences.Editor.class.getClassLoader(),
                    new Class<?>[]{SharedPreferences.Editor.class}, (proxy, metodo, argumentos) -> {
                        switch (metodo.getName()) {
                            case "putBoolean":
                            case "putString":
                                cambios.put((String) argumentos[0], argumentos[1]);
                                return proxy;
                            case "commit":
                                escriturasSincronas++;
                                valores.putAll(cambios);
                                return escrituraCorrecta;
                            case "apply":
                                escriturasAsincronas++;
                                valores.putAll(cambios);
                                return null;
                            default: throw new UnsupportedOperationException(metodo.getName());
                        }
                    });
        }
    }
}
