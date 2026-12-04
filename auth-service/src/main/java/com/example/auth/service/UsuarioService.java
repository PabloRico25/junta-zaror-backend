package com.example.auth.service;

import com.example.auth.dto.LoginRequest;
import com.example.auth.dto.LoginResponse;
import com.example.auth.dto.PerfilRequest;
import com.example.auth.dto.RecuperarRequest;
import com.example.auth.dto.RecuperarResponse;
import com.example.auth.dto.RegistroRequest;
import com.example.auth.dto.RestablecerRequest;
import com.example.auth.dto.UsuarioDTO;
import com.example.auth.model.Usuario;
import com.example.auth.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class UsuarioService {

    private static final Logger logger = LoggerFactory.getLogger(UsuarioService.class);

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private HashService hashService;

    // Modo demostración: no hay servidor de correo, así que el código de recuperación se devuelve en la respuesta.
    // En un sistema real se enviaría por correo y esto iría en false.
    @Value("${recuperacion.devolver-codigo:true}")
    private boolean devolverCodigo;

    // Los códigos de recuperación viven solo en memoria y duran 10 minutos. Si el servidor se reinicia, se pierden.
    // No visto en clase: ConcurrentHashMap es un Map que aguanta varias peticiones a la vez, y "record" es una clase corta
    // que solo guarda datos (aquí el código y cuándo vence).
    private static final long VIGENCIA_CODIGO_MS = 10L * 60 * 1000;
    private final Map<String, CodigoRecuperacion> codigos = new ConcurrentHashMap<>();

    private record CodigoRecuperacion(String codigo, long expira) {
    }

    public LoginResponse login(LoginRequest pedido) {
        logger.info("Intento de login");
        if (pedido.getCorreo() == null || pedido.getCorreo().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe tu correo");
        }
        if (pedido.getClave() == null || pedido.getClave().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe tu clave");
        }

        Usuario usuario = usuarioRepository.findByCorreo(pedido.getCorreo());
        if (usuario == null || !hashService.sha256(pedido.getClave()).equals(usuario.getClave())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Correo o clave incorrectos");
        }

        // La puerta solo la puede activar la directiva.
        boolean puerta = "PUERTA".equals(pedido.getDispositivo());
        if (puerta && !"DIRECTIVA".equals(usuario.getRol())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo la directiva puede activar la puerta");
        }

        String token = jwtService.generarToken(usuario, puerta);
        return new LoginResponse(token, UsuarioDTO.fromModel(usuario));
    }

    // La lista la puede pedir cualquier sesión (la app muestra nombres), así que va sin correos: un vecino no
    // necesita el correo de los demás. Se envía vacío y no null, porque la app lo declara no nulo.
    public List<UsuarioDTO> listar() {
        return usuarioRepository.findAll().stream()
                .map(UsuarioDTO::fromModel)
                .peek(dto -> dto.setCorreo(""))
                .collect(Collectors.toList());
    }

    // Crea una cuenta nueva. Todo registro es VECINO: la directiva no se puede crear desde la app.
    public LoginResponse registrar(RegistroRequest pedido) {
        ValidacionUsuario.nombre(pedido.getNombre());
        ValidacionUsuario.correo(pedido.getCorreo());
        ValidacionUsuario.clave(pedido.getClave());

        String correo = pedido.getCorreo().trim();
        if (usuarioRepository.findByCorreo(correo) != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese correo ya tiene una cuenta");
        }

        Usuario nuevo = new Usuario(null, pedido.getNombre().trim(), correo,
                hashService.sha256(pedido.getClave()), "VECINO", "");
        usuarioRepository.save(nuevo);
        logger.info("Cuenta nueva creada");
        return new LoginResponse(jwtService.generarToken(nuevo, false), UsuarioDTO.fromModel(nuevo));
    }

    // Edita nombre y correo de la persona que tiene la sesión abierta (el id sale del token, no del cuerpo).
    // Devuelve un token nuevo porque el nombre y el correo viajan dentro del token.
    public LoginResponse actualizarPerfil(String encabezado, PerfilRequest pedido) {
        Long id = jwtService.idDelEncabezado(encabezado);
        if (id == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "La sesión no es válida");
        }
        ValidacionUsuario.nombre(pedido.getNombre());
        ValidacionUsuario.correo(pedido.getCorreo());

        Usuario usuario = usuarioRepository.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No existe el usuario"));

        String correo = pedido.getCorreo().trim();
        Usuario otro = usuarioRepository.findByCorreo(correo);
        if (otro != null && !otro.getId().equals(usuario.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese correo ya lo usa otra cuenta");
        }

        usuario.setNombre(pedido.getNombre().trim());
        usuario.setCorreo(correo);
        usuarioRepository.save(usuario);
        return new LoginResponse(jwtService.generarToken(usuario, false), UsuarioDTO.fromModel(usuario));
    }

    // Paso 1 de la recuperación: genera un código de 6 dígitos. El mensaje es el mismo exista o no el correo.
    // Ojo: en modo demostración el código solo viene si el correo existe, así que se nota qué correos tienen cuenta.
    // Con devolver-codigo en false (el código iría por correo) la respuesta sería igual en los dos casos.
    public RecuperarResponse recuperar(RecuperarRequest pedido) {
        ValidacionUsuario.correo(pedido.getCorreo());
        String correo = pedido.getCorreo().trim();
        String mensaje = "Si el correo tiene una cuenta, se generó un código de recuperación";

        String codigo = null;
        if (usuarioRepository.findByCorreo(correo) != null) {
            // No visto en clase: SecureRandom da números al azar más difíciles de adivinar que Random; el formato %06d rellena con ceros.
            codigo = String.format("%06d", new java.security.SecureRandom().nextInt(1_000_000));
            codigos.put(correo, new CodigoRecuperacion(codigo, System.currentTimeMillis() + VIGENCIA_CODIGO_MS));
        }
        return new RecuperarResponse(mensaje, devolverCodigo ? codigo : null);
    }

    // Paso 2: con el código correcto se cambia la clave. El código se usa una sola vez.
    public void restablecer(RestablecerRequest pedido) {
        ValidacionUsuario.correo(pedido.getCorreo());
        if (pedido.getCodigo() == null || pedido.getCodigo().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe el código");
        }
        ValidacionUsuario.clave(pedido.getClaveNueva());

        String correo = pedido.getCorreo().trim();
        CodigoRecuperacion guardado = codigos.get(correo);
        if (guardado == null || guardado.expira() < System.currentTimeMillis()
                || !guardado.codigo().equals(pedido.getCodigo().trim())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El código no es válido o ya venció");
        }

        Usuario usuario = usuarioRepository.findByCorreo(correo);
        if (usuario == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El código no es válido o ya venció");
        }
        usuario.setClave(hashService.sha256(pedido.getClaveNueva()));
        usuarioRepository.save(usuario);
        codigos.remove(correo);
    }
}
