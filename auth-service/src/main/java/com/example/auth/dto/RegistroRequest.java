package com.example.auth.dto;

import lombok.Data;

// Lo que envía la app al crear una cuenta. El rol no se pide: todo registro nuevo es VECINO.
@Data
public class RegistroRequest {

    private String nombre;
    private String correo;
    private String clave;
}
