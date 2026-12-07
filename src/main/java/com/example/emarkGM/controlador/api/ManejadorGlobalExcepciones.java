package com.example.emarkGM.controlador.api;

import com.example.emarkGM.controlador.config.FiltroCorrelacion;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Centraliza el registro y la respuesta de errores de la API.
 *
 * <p>Los errores de negocio se registran en nivel WARN (son esperados y
 * controlados); los errores no controlados se registran en nivel ERROR con la
 * traza completa y el identificador de correlación de la petición.</p>
 */
@RestControllerAdvice
public class ManejadorGlobalExcepciones {

    private static final Logger log = LoggerFactory.getLogger(ManejadorGlobalExcepciones.class);

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, Object>> manejarNoEncontrado(NoSuchElementException excepcion,
                                                                   HttpServletRequest peticion) {
        log.warn("Recurso no encontrado: {}", excepcion.getMessage());
        return construirRespuesta(HttpStatus.NOT_FOUND, excepcion.getMessage(), peticion);
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    public ResponseEntity<Map<String, Object>> manejarErrorNegocio(RuntimeException excepcion,
                                                                   HttpServletRequest peticion) {
        log.warn("Regla de negocio incumplida: {}", excepcion.getMessage());
        return construirRespuesta(HttpStatus.BAD_REQUEST, excepcion.getMessage(), peticion);
    }

    /**
     * Un recurso estático inexistente (por ejemplo, /favicon.ico) no es un error
     * interno del servidor: debe responder 404 y no ensuciar el log con trazas.
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> manejarRecursoEstaticoNoEncontrado(
            NoResourceFoundException excepcion,
            HttpServletRequest peticion) {
        log.debug("Recurso estático no encontrado: {}", excepcion.getResourcePath());
        return construirRespuesta(HttpStatus.NOT_FOUND, "Recurso no encontrado", peticion);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> manejarErrorNoControlado(Exception excepcion,
                                                                        HttpServletRequest peticion) {
        log.error("Error no controlado procesando la petición {}", peticion.getRequestURI(), excepcion);
        return construirRespuesta(HttpStatus.INTERNAL_SERVER_ERROR,
                "Ocurrió un error interno. Contacta al administrador con el identificador de correlación.",
                peticion);
    }

    private ResponseEntity<Map<String, Object>> construirRespuesta(HttpStatus estado,
                                                                   String mensaje,
                                                                   HttpServletRequest peticion) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("timestamp", LocalDateTime.now().toString());
        cuerpo.put("estado", estado.value());
        cuerpo.put("error", estado.getReasonPhrase());
        cuerpo.put("mensaje", mensaje);
        cuerpo.put("ruta", peticion.getRequestURI());
        cuerpo.put("idCorrelacion", MDC.get(FiltroCorrelacion.CLAVE_MDC_CORRELACION));
        return ResponseEntity.status(estado).body(cuerpo);
    }
}
