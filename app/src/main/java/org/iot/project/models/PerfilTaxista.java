package org.iot.project.models;

import androidx.annotation.Nullable;

/** Datos que el propio taxista puede editar en su perfil; el documento y la habilitación no. */
public final class PerfilTaxista {

    private final String nombres;
    private final String apellidos;
    private final String correo;
    private final String telefono;
    private final String domicilio;
    private final String placa;
    @Nullable private final String nuevaPassword;

    public PerfilTaxista(String nombres, String apellidos, String correo, String telefono,
                         String domicilio, String placa, @Nullable String nuevaPassword) {
        this.nombres = nombres;
        this.apellidos = apellidos;
        this.correo = correo;
        this.telefono = telefono;
        this.domicilio = domicilio;
        this.placa = placa;
        this.nuevaPassword = nuevaPassword;
    }

    public String getNombres() { return nombres; }
    public String getApellidos() { return apellidos; }
    public String getCorreo() { return correo; }
    public String getTelefono() { return telefono; }
    public String getDomicilio() { return domicilio; }
    public String getPlaca() { return placa; }
    @Nullable public String getNuevaPassword() { return nuevaPassword; }
}
