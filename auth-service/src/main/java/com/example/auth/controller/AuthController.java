package com.example.auth.controller;

import com.example.auth.dto.LoginRequest;
import com.example.auth.dto.LoginResponse;
import com.example.auth.dto.PerfilRequest;
import com.example.auth.dto.RecuperarRequest;
import com.example.auth.dto.RecuperarResponse;
import com.example.auth.dto.RegistroRequest;
import com.example.auth.dto.RestablecerRequest;
import com.example.auth.dto.UsuarioDTO;
import com.example.auth.service.UsuarioService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class AuthController {

    @Autowired
    private UsuarioService usuarioService;

    @PostMapping("/auth/login")
    public LoginResponse login(@RequestBody LoginRequest pedido) {
        return usuarioService.login(pedido);
    }

    @GetMapping("/usuarios")
    public List<UsuarioDTO> listar() {
        return usuarioService.listar();
    }

    @PostMapping("/auth/registro")
    public LoginResponse registrar(@RequestBody RegistroRequest pedido) {
        return usuarioService.registrar(pedido);
    }

    @PostMapping("/auth/recuperar")
    public RecuperarResponse recuperar(@RequestBody RecuperarRequest pedido) {
        return usuarioService.recuperar(pedido);
    }

    @PostMapping("/auth/restablecer")
    public void restablecer(@RequestBody RestablecerRequest pedido) {
        usuarioService.restablecer(pedido);
    }

    // No visto en clase: @RequestHeader entrega un encabezado de la petición (aquí el token de la sesión).
    // La ruta pasa por el gateway, que ya exige un token válido; aquí se lee de ese token quién es la persona.
    @PutMapping("/usuarios/yo")
    public LoginResponse actualizarPerfil(@RequestHeader(value = "Authorization", required = false) String encabezado,
                                          @RequestBody PerfilRequest pedido) {
        return usuarioService.actualizarPerfil(encabezado, pedido);
    }
}
