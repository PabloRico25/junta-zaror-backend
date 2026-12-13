package com.example.auth;

import com.example.auth.dto.PerfilRequest;
import com.example.auth.dto.RecuperarRequest;
import com.example.auth.dto.RegistroRequest;
import com.example.auth.dto.RestablecerRequest;
import com.example.auth.model.Usuario;
import com.example.auth.repository.UsuarioRepository;
import com.example.auth.service.HashService;
import com.example.auth.service.JwtService;
import com.example.auth.service.UsuarioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Spy
    private HashService hashService = new HashService();

    @Spy
    private JwtService jwtService = new JwtService("clave-de-prueba-de-al-menos-32-caracteres-ok");

    @InjectMocks
    private UsuarioService servicio;

    private Usuario juan;

    @BeforeEach
    void preparar() {
        // No visto en clase: ReflectionTestUtils pone un valor en un campo privado, porque en la prueba Spring no lo llena solo.
        ReflectionTestUtils.setField(servicio, "devolverCodigo", true);
        juan = new Usuario(1L, "Juan Pérez", "juan.perez@zaror.test", hashService.sha256("1234"), "VECINO", "");
    }

    private int estado(Runnable accion) {
        ResponseStatusException e = assertThrows(ResponseStatusException.class, accion::run);
        return e.getStatusCode().value();
    }

    private RegistroRequest registro(String nombre, String correo, String clave) {
        RegistroRequest r = new RegistroRequest();
        r.setNombre(nombre);
        r.setCorreo(correo);
        r.setClave(clave);
        return r;
    }

    @Test
    void registroCreaUnVecinoYDevuelveSesion() {
        when(usuarioRepository.findByCorreo("nuevo@zaror.test")).thenReturn(null);

        var respuesta = servicio.registrar(registro("Rosa Díaz", "nuevo@zaror.test", "abcd"));

        assertEquals("VECINO", respuesta.getUsuario().getRol());
        assertNotNull(respuesta.getToken());
    }

    @Test
    void registroRechazaCamposInvalidos() {
        assertEquals(400, estado(() -> servicio.registrar(registro("", "a@b.cl", "abcd"))));
        assertEquals(400, estado(() -> servicio.registrar(registro("Rosa", "sin-arroba", "abcd"))));
        assertEquals(400, estado(() -> servicio.registrar(registro("Rosa", "a@b.cl", "123"))));
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void registroRechazaUnCorreoYaUsado() {
        when(usuarioRepository.findByCorreo(juan.getCorreo())).thenReturn(juan);

        assertEquals(409, estado(() -> servicio.registrar(registro("Otro Juan", juan.getCorreo(), "abcd"))));
    }

    @Test
    void perfilSinTokenValidoDa401() {
        PerfilRequest p = new PerfilRequest();
        p.setNombre("Juan P.");
        p.setCorreo("juan.perez@zaror.test");

        assertEquals(401, estado(() -> servicio.actualizarPerfil(null, p)));
        assertEquals(401, estado(() -> servicio.actualizarPerfil("Bearer falso", p)));
    }

    @Test
    void perfilActualizaNombreYCorreo() {
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(juan));
        when(usuarioRepository.findByCorreo("juan.nuevo@zaror.test")).thenReturn(null);
        String token = jwtService.generarToken(juan, false);
        PerfilRequest p = new PerfilRequest();
        p.setNombre("Juan Pérez Soto");
        p.setCorreo("juan.nuevo@zaror.test");

        var respuesta = servicio.actualizarPerfil("Bearer " + token, p);

        assertEquals("Juan Pérez Soto", respuesta.getUsuario().getNombre());
        assertEquals("juan.nuevo@zaror.test", respuesta.getUsuario().getCorreo());
    }

    @Test
    void perfilRechazaElCorreoDeOtraPersona() {
        Usuario ana = new Usuario(2L, "Ana Muñoz", "ana.munoz@zaror.test", "x", "VECINO", "");
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(juan));
        when(usuarioRepository.findByCorreo(ana.getCorreo())).thenReturn(ana);
        String token = jwtService.generarToken(juan, false);
        PerfilRequest p = new PerfilRequest();
        p.setNombre("Juan Pérez");
        p.setCorreo(ana.getCorreo());

        assertEquals(409, estado(() -> servicio.actualizarPerfil("Bearer " + token, p)));
    }

    @Test
    void recuperarYRestablecerCambiaLaClave() {
        when(usuarioRepository.findByCorreo(juan.getCorreo())).thenReturn(juan);
        RecuperarRequest pedido = new RecuperarRequest();
        pedido.setCorreo(juan.getCorreo());

        String codigo = servicio.recuperar(pedido).getCodigo();
        assertNotNull(codigo);

        RestablecerRequest r = new RestablecerRequest();
        r.setCorreo(juan.getCorreo());
        r.setCodigo(codigo);
        r.setClaveNueva("nueva1");
        servicio.restablecer(r);

        assertEquals(hashService.sha256("nueva1"), juan.getClave());
        // El código sirve una sola vez
        assertEquals(400, estado(() -> servicio.restablecer(r)));
    }

    @Test
    void recuperarConCorreoDesconocidoNoEntregaCodigo() {
        when(usuarioRepository.findByCorreo("nadie@zaror.test")).thenReturn(null);
        RecuperarRequest pedido = new RecuperarRequest();
        pedido.setCorreo("nadie@zaror.test");

        var respuesta = servicio.recuperar(pedido);

        assertNull(respuesta.getCodigo());
        assertNotNull(respuesta.getMensaje());
    }

    @Test
    void restablecerConCodigoIncorrectoSeRechaza() {
        when(usuarioRepository.findByCorreo(juan.getCorreo())).thenReturn(juan);
        RecuperarRequest pedido = new RecuperarRequest();
        pedido.setCorreo(juan.getCorreo());
        servicio.recuperar(pedido);

        RestablecerRequest r = new RestablecerRequest();
        r.setCorreo(juan.getCorreo());
        r.setCodigo("000000x");
        r.setClaveNueva("nueva1");

        assertEquals(400, estado(() -> servicio.restablecer(r)));
        verify(usuarioRepository, never()).save(any());
    }
}
