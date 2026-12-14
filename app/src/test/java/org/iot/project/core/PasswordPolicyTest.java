package org.iot.project.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PasswordPolicyTest {

    @Test
    public void aceptaUnaContrasenaConLongitudYVariedadMinima() {
        assertTrue(PasswordPolicy.valida("ClaveSegura1"));
        assertTrue(PasswordPolicy.valida("MiClaveSegura1"));
    }

    @Test
    public void rechazaLasQueNoCumplenLaPolitica() {
        assertFalse(PasswordPolicy.valida(null));
        assertFalse(PasswordPolicy.valida(""));
        assertFalse(PasswordPolicy.valida("        "));
        assertFalse(PasswordPolicy.valida("corta1A"));
        assertFalse(PasswordPolicy.valida("sinmayuscula1"));
        assertFalse(PasswordPolicy.valida("SINMINUSCULA1"));
        assertFalse(PasswordPolicy.valida("SinNumero"));
        assertFalse(PasswordPolicy.valida("ClaveSegura1".repeat(20)));
    }
}
