package org.iot.project.models;

import org.junit.Test;
import java.time.LocalDate;
import static org.junit.Assert.*;

public class RegistroClienteTest {
    private static final LocalDate HOY = LocalDate.of(2026, 11, 15);
    @Test public void aceptaLosTresTiposDeDocumentoYNoImponeMayoriaDeEdad() {
        for (String tipo : RegistroCliente.TIPOS_DOCUMENTO) {
            User usuario = completo().withDocumento(tipo, "DNI".equals(tipo) ? "00123456" : "AB0123");
            usuario.withNacimiento("2020-02-29");
            RegistroCliente.validar(usuario, HOY);
        }
    }
    @Test public void exigeNombresYApellidosSinAceptarSoloEspacios() {
        User usuario = completo(); usuario.setNombres("  ");
        error(usuario, RegistroCliente.Campo.NOMBRES);
        usuario = completo(); usuario.setApellidos(null);
        error(usuario, RegistroCliente.Campo.APELLIDOS);
    }
    @Test public void tipoDebeSerUnaOpcionDelFormulario() {
        error(completo().withDocumento("Licencia", "12345678"), RegistroCliente.Campo.TIPO_DOCUMENTO);
    }
    @Test public void elDniConservaCerosYExigeOchoDigitos() {
        RegistroCliente.validar(completo().withDocumento("DNI", "00123456"), HOY);
        for (String dni : new String[]{"1234567", "123456789", "A1234567", "12 34567", ""})
            error(completo().withDocumento("DNI", dni), RegistroCliente.Campo.NUMERO_DOCUMENTO);
    }
    @Test public void pasaporteYCarnetAdmitenLetrasYNumerosSinInventarLongitudLegal() {
        for (String tipo : new String[]{"PASAPORTE", "CARNET_EXTRANJERIA"}) {
            RegistroCliente.validar(completo().withDocumento(tipo, "ABC"), HOY);
            RegistroCliente.validar(completo().withDocumento(tipo, "AB" + "1".repeat(28)), HOY);
            error(completo().withDocumento(tipo, "A/1234"), RegistroCliente.Campo.NUMERO_DOCUMENTO);
        }
    }
    @Test public void nacimientoEsFechaRealIsoNoFutura() {
        for (String fecha : new String[]{null, "", "15/11/2000", "2023-02-29", "2026-11-16"})
            error(completo().withNacimiento(fecha), RegistroCliente.Campo.FECHA_NACIMIENTO);
        RegistroCliente.validar(completo().withNacimiento("2026-11-15"), HOY);
    }
    @Test public void correoDebeEstarCompleto() {
        for (String correo : new String[]{null, "", "cliente@", "cliente@example", "cli ente@example.test"}) {
            User usuario = completo(); usuario.setEmail(correo); error(usuario, RegistroCliente.Campo.CORREO);
        }
    }
    @Test public void telefonoObligatorioAdmiteCodigoDePaisYSeparadores() {
        User usuario = completo(); usuario.setTelefono("+51 (999) 123-456"); RegistroCliente.validar(usuario, HOY);
        for (String telefono : new String[]{null, "", "123", "+5199912345678901", "999ABC123", "99+1234567"}) {
            usuario = completo(); usuario.setTelefono(telefono); error(usuario, RegistroCliente.Campo.TELEFONO);
        }
    }
    @Test public void domicilioObligatorioTieneLimiteYNoAdmiteNulosDeControl() {
        for (String domicilio : new String[]{null, " ", "x".repeat(301), "Calle" + (char)0 + "123"}) {
            User usuario = completo(); usuario.setDireccion(domicilio); error(usuario, RegistroCliente.Campo.DOMICILIO);
        }
    }
    private static void error(User usuario, RegistroCliente.Campo campo) {
        RegistroCliente.Validacion error = assertThrows(RegistroCliente.Validacion.class, () -> RegistroCliente.validar(usuario, HOY));
        assertEquals(campo, error.getCampo()); assertFalse(error.getMessage().isBlank());
    }
    private static User completo() {
        User usuario = new User("", "Ana María", "López Ñahui", Role.CLIENTE)
                .withDocumento("DNI", "00123456").withNacimiento("2000-02-29");
        usuario.setEmail("cliente@example.test"); usuario.setTelefono("999123456"); usuario.setDireccion("Calle Lima 123");
        return usuario;
    }
}
