package com.example.emarkGM.modelo.servicio;

import com.example.emarkGM.modelo.respuesta.RespuestaAutenticacion;
import com.example.emarkGM.modelo.solicitud.SolicitudInicioSesion;
import com.example.emarkGM.modelo.solicitud.SolicitudRegistro;
import com.example.emarkGM.modelo.entidad.Usuario;
import com.example.emarkGM.modelo.repositorio.RepositorioUsuario;
import com.example.emarkGM.monitoreo.MetricasSistema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class ServicioAutenticacionImpl implements ServicioAutenticacion {

    private static final Logger log = LoggerFactory.getLogger(ServicioAutenticacionImpl.class);

    private final RepositorioUsuario repositorioUsuario;
    private final PasswordEncoder codificadorContrasena;
    private final ServicioJwt servicioJwt;
    private final MetricasSistema metricasSistema;

    public ServicioAutenticacionImpl(RepositorioUsuario repositorioUsuario,
                                     PasswordEncoder codificadorContrasena,
                                     ServicioJwt servicioJwt,
                                     MetricasSistema metricasSistema) {
        this.repositorioUsuario = repositorioUsuario;
        this.codificadorContrasena = codificadorContrasena;
        this.servicioJwt = servicioJwt;
        this.metricasSistema = metricasSistema;
    }

    @Override
    public RespuestaAutenticacion iniciarSesion(SolicitudInicioSesion solicitud) {
        Usuario usuario;
        try {
            usuario = repositorioUsuario.findByCorreo(solicitud.getCorreo())
                    .orElseThrow(() -> new RuntimeException("Credenciales incorrectas: usuario no encontrado"));
        } catch (RuntimeException excepcion) {
            metricasSistema.registrarIntentoInicioSesion(false);
            log.warn("Inicio de sesión fallido correo={} motivo=usuario_no_encontrado",
                    enmascararCorreo(solicitud.getCorreo()));
            throw excepcion;
        }

        if (!codificadorContrasena.matches(solicitud.getContrasena(), usuario.getContrasena())) {
            metricasSistema.registrarIntentoInicioSesion(false);
            log.warn("Inicio de sesión fallido correo={} motivo=contrasena_incorrecta",
                    enmascararCorreo(solicitud.getCorreo()));
            throw new RuntimeException("Credenciales incorrectas: contraseña errónea");
        }

        String token = servicioJwt.generarToken(usuario.getCorreo(), usuario.getRol());
        metricasSistema.registrarIntentoInicioSesion(true);
        log.info("Inicio de sesión exitoso usuarioId={} correo={} rol={}",
                usuario.getId(), enmascararCorreo(usuario.getCorreo()), usuario.getRol());
        return new RespuestaAutenticacion(token, usuario.getId(), usuario.getNombre(),
                usuario.getCorreo(), usuario.getRol());
    }

    @Override
    public RespuestaAutenticacion registrar(SolicitudRegistro solicitud) {
        if (repositorioUsuario.existsByCorreo(solicitud.getCorreo())) {
            log.warn("Registro rechazado: correo ya registrado correo={}",
                    enmascararCorreo(solicitud.getCorreo()));
            throw new RuntimeException("El correo electrónico ya se encuentra registrado");
        }

        String rol = (solicitud.getRol() != null && !solicitud.getRol().isBlank())
                ? solicitud.getRol()
                : "ROLE_COMPRADOR";

        Usuario usuario = new Usuario(
                solicitud.getNombre(),
                solicitud.getCorreo(),
                codificadorContrasena.encode(solicitud.getContrasena()),
                rol
        );

        Usuario usuarioGuardado = repositorioUsuario.save(usuario);
        String token = servicioJwt.generarToken(usuarioGuardado.getCorreo(), usuarioGuardado.getRol());
        log.info("Usuario registrado usuarioId={} correo={} rol={}",
                usuarioGuardado.getId(), enmascararCorreo(usuarioGuardado.getCorreo()), usuarioGuardado.getRol());

        return new RespuestaAutenticacion(token, usuarioGuardado.getId(), usuarioGuardado.getNombre(),
                usuarioGuardado.getCorreo(), usuarioGuardado.getRol());
    }

    private String enmascararCorreo(String correo) {
        if (correo == null || correo.isBlank() || !correo.contains("@")) {
            return "anonimo";
        }
        int posicion = correo.indexOf('@');
        String usuario = correo.substring(0, posicion);
        String dominio = correo.substring(posicion);
        if (usuario.length() <= 2) {
            return usuario.charAt(0) + "***" + dominio;
        }
        return usuario.substring(0, 2) + "***" + dominio;
    }
}
