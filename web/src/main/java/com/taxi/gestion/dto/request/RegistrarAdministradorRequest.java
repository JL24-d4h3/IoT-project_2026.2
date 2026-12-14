package com.taxi.gestion.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Peticion sensible: no genera toString ni devuelve la contrasena al serializar. */
public class RegistrarAdministradorRequest {
    @NotBlank @Pattern(regexp = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}",
            message = "La solicitud debe tener un UUID valido")
    private String solicitudId;
    @NotBlank @Size(max = 100) private String nombres;
    @NotBlank @Size(max = 100) private String apellidos;
    @NotBlank @Email @Size(max = 254) private String email;
    @Size(max = 30) private String telefono;
    @NotBlank @Size(min = 8, max = 128, message = "La contrasena debe tener entre 8 y 128 caracteres")
    @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,128}$",
            message = "La contrasena debe incluir mayuscula, minuscula y numero")
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String contrasena;

    public String getSolicitudId() { return solicitudId; }
    public void setSolicitudId(String valor) { solicitudId = valor; }
    public String getNombres() { return nombres; }
    public void setNombres(String valor) { nombres = valor; }
    public String getApellidos() { return apellidos; }
    public void setApellidos(String valor) { apellidos = valor; }
    public String getEmail() { return email; }
    public void setEmail(String valor) { email = valor; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String valor) { telefono = valor; }
    public String getContrasena() { return contrasena; }
    public void setContrasena(String valor) { contrasena = valor; }
}
