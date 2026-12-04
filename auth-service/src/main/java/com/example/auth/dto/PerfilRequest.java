package com.example.auth.dto;

import lombok.Data;

// Los datos que una persona puede cambiar de su perfil. El rol y el cargo no se pueden editar desde aquí.
@Data
public class PerfilRequest {

    private String nombre;
    private String correo;
}
