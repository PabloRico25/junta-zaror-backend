package com.example.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

// El código solo viene lleno cuando recuperacion.devolver-codigo=true (modo demostración, sin correo real).
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RecuperarResponse {

    private String mensaje;
    private String codigo;
}
