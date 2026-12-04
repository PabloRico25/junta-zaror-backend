package com.example.auth.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.regex.Pattern;

// Las reglas de cada campo, en un solo lugar para que el registro, el perfil y la recuperación digan lo mismo.
// Son las mismas que valida la app, porque el servidor no puede fiarse de que la app las haya revisado.
public final class ValidacionUsuario {

    private static final Pattern CORREO = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$");

    private ValidacionUsuario() {
    }

    public static void nombre(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            throw error("Escribe tu nombre");
        }
        if (nombre.trim().length() < 3) {
            throw error("El nombre debe tener al menos 3 caracteres");
        }
        if (nombre.trim().length() > 60) {
            throw error("El nombre no puede pasar de 60 caracteres");
        }
    }

    public static void correo(String correo) {
        if (correo == null || correo.isBlank()) {
            throw error("Escribe tu correo");
        }
        if (!CORREO.matcher(correo.trim()).matches()) {
            throw error("Escribe un correo válido");
        }
    }

    public static void clave(String clave) {
        if (clave == null || clave.isBlank()) {
            throw error("Escribe tu clave");
        }
        if (clave.length() < 4) {
            throw error("La clave debe tener al menos 4 caracteres");
        }
    }

    private static ResponseStatusException error(String mensaje) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensaje);
    }
}
