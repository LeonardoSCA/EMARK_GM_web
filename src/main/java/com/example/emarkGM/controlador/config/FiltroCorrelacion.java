package com.example.emarkGM.controlador.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Agrega un identificador de correlación a cada petición HTTP.
 *
 * <p>El identificador viaja en la cabecera {@code X-Correlation-ID}, se propaga
 * a todos los logs de la petición mediante MDC y se devuelve al cliente. De esta
 * forma es posible reconstruir el recorrido completo de una operación en los
 * logs estructurados.</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class FiltroCorrelacion extends OncePerRequestFilter {

    public static final String CABECERA_CORRELACION = "X-Correlation-ID";
    public static final String CLAVE_MDC_CORRELACION = "correlationId";
    private static final Logger log = LoggerFactory.getLogger(FiltroCorrelacion.class);

    @Override
    protected void doFilterInternal(HttpServletRequest peticion,
                                    HttpServletResponse respuesta,
                                    FilterChain cadena) throws ServletException, IOException {
        String idCorrelacion = peticion.getHeader(CABECERA_CORRELACION);
        if (idCorrelacion == null || idCorrelacion.isBlank()) {
            idCorrelacion = UUID.randomUUID().toString();
        }

        MDC.put(CLAVE_MDC_CORRELACION, idCorrelacion);
        MDC.put("metodoHttp", peticion.getMethod());
        MDC.put("ruta", peticion.getRequestURI());
        respuesta.setHeader(CABECERA_CORRELACION, idCorrelacion);

        long inicio = System.nanoTime();
        try {
            cadena.doFilter(peticion, respuesta);
        } finally {
            long duracionMs = (System.nanoTime() - inicio) / 1_000_000;
            int estado = respuesta.getStatus();
            if (estado >= 500) {
                log.error("Petición finalizada con error estado={} duracionMs={}", estado, duracionMs);
            } else if (estado >= 400) {
                log.warn("Petición finalizada con advertencia estado={} duracionMs={}", estado, duracionMs);
            } else {
                log.debug("Petición finalizada estado={} duracionMs={}", estado, duracionMs);
            }
            MDC.remove("metodoHttp");
            MDC.remove("ruta");
            MDC.remove(CLAVE_MDC_CORRELACION);
        }
    }
}
