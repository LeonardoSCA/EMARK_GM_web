package com.example.emarkGM.controlador.config;

import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
public class ConfiguracionSeguridad {

    private final FiltroAutenticacionJwt filtroAutenticacionJwt;

    public ConfiguracionSeguridad(FiltroAutenticacionJwt filtroAutenticacionJwt) {
        this.filtroAutenticacionJwt = filtroAutenticacionJwt;
    }

    @Bean
    public SecurityFilterChain cadenaFiltros(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .headers(headers -> headers
                .contentTypeOptions(cto -> {})
                .frameOptions(fo -> fo.sameOrigin())
                .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31536000))
            )
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // Sin esta configuración Spring devuelve 403 tanto para token ausente
            // como para permisos insuficientes. Distinguimos 401 (no autenticado)
            // de 403 (autenticado sin permisos) para que el frontend reaccione.
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((peticion, respuesta, excepcion) ->
                    escribirError(respuesta, HttpServletResponse.SC_UNAUTHORIZED,
                        "Debes iniciar sesión o tu sesión expiró"))
                .accessDeniedHandler((peticion, respuesta, excepcion) ->
                    escribirError(respuesta, HttpServletResponse.SC_FORBIDDEN,
                        "No tienes permisos para realizar esta operación")))
            .authorizeHttpRequests(auth -> auth
                // Rutas públicas de autenticación y recursos estáticos
                .requestMatchers("/api/autenticacion/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/productos/**", "/api/categorias/**").permitAll()

                // Rutas exclusivas del Administrador
                .requestMatchers(HttpMethod.POST, "/api/productos/**", "/api/categorias/**").hasAuthority("ROLE_ADMINISTRADOR")
                .requestMatchers(HttpMethod.PUT, "/api/productos/**", "/api/categorias/**").hasAuthority("ROLE_ADMINISTRADOR")
                .requestMatchers(HttpMethod.DELETE, "/api/productos/**", "/api/categorias/**").hasAuthority("ROLE_ADMINISTRADOR")

                // Pedidos: Comprador y Administrador
                .requestMatchers(HttpMethod.GET, "/api/pedidos").hasAuthority("ROLE_ADMINISTRADOR")
                .requestMatchers(HttpMethod.PATCH, "/api/pedidos/**").hasAuthority("ROLE_ADMINISTRADOR")
                .requestMatchers(HttpMethod.POST, "/api/pedidos/**").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/pedidos/**").authenticated()

                // Actuator: salud e info públicos (sin detalles sensibles);
                // métricas, loggers y Prometheus solo para administradores.
                .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/actuator/prometheus").permitAll()
                .requestMatchers("/actuator/**").hasAuthority("ROLE_ADMINISTRADOR")

                // Mantenimiento y monitoreo operativo: solo administradores
                .requestMatchers("/api/mantenimiento/**").hasAuthority("ROLE_ADMINISTRADOR")

                .anyRequest().permitAll()
            )
            .addFilterBefore(filtroAutenticacionJwt, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource fuenteConfiguracionCors() {
        CorsConfiguration configuracion = new CorsConfiguration();
        configuracion.setAllowedOriginPatterns(List.of("*"));
        configuracion.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD"));
        configuracion.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Origin", "X-Requested-With"));
        configuracion.setAllowCredentials(false);

        UrlBasedCorsConfigurationSource fuente = new UrlBasedCorsConfigurationSource();
        fuente.registerCorsConfiguration("/**", configuracion);
        return fuente;
    }

    private static void escribirError(HttpServletResponse respuesta, int estado, String mensaje)
            throws java.io.IOException {
        respuesta.setStatus(estado);
        respuesta.setContentType(MediaType.APPLICATION_JSON_VALUE);
        respuesta.setCharacterEncoding("UTF-8");
        String idCorrelacion = MDC.get("correlationId");
        String cuerpo = "{\"estado\":" + estado
                + ",\"error\":\"" + mensaje.replace("\"", "'") + "\""
                + ",\"idCorrelacion\":\"" + (idCorrelacion == null ? "" : idCorrelacion) + "\"}";
        respuesta.getWriter().write(cuerpo);
    }
}
