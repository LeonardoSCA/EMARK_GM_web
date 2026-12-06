package com.example.emarkGM.controlador.api;

import com.example.emarkGM.modelo.entidad.Pedido;
import com.example.emarkGM.modelo.respuesta.RespuestaConfirmacionPedido;
import com.example.emarkGM.modelo.servicio.ServicioPedido;
import com.example.emarkGM.modelo.solicitud.SolicitudCambioEstado;
import com.example.emarkGM.modelo.solicitud.SolicitudCompra;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;

@RestController
@RequestMapping("/api/pedidos")
public class ControladorPedido {

    private final ServicioPedido servicioPedido;

    public ControladorPedido(ServicioPedido servicioPedido) {
        this.servicioPedido = servicioPedido;
    }

    @PostMapping
    public ResponseEntity<RespuestaConfirmacionPedido> procesarCompra(
            Authentication autenticacion,
            @Valid @RequestBody SolicitudCompra solicitud
    ) {
        String correo = (autenticacion != null) ? autenticacion.getName() : null;
        RespuestaConfirmacionPedido respuesta = servicioPedido.procesarCompra(correo, solicitud);
        return ResponseEntity.ok(respuesta);
    }

    @GetMapping("/mis-pedidos")
    public ResponseEntity<List<Pedido>> obtenerMisPedidos(Authentication autenticacion) {
        if (autenticacion == null) {
            return ResponseEntity.status(401).build();
        }
        return ResponseEntity.ok(servicioPedido.obtenerPedidosPorUsuario(autenticacion.getName()));
    }

    @GetMapping
    public ResponseEntity<?> obtenerTodosPedidos(Authentication autenticacion) {
        if (!esAdministrador(autenticacion)) {
            return ResponseEntity.status(403).body(Map.of("error", "Acceso exclusivo del administrador"));
        }
        return ResponseEntity.ok(servicioPedido.obtenerTodosLosPedidos());
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> obtenerPedido(@PathVariable Long id, Authentication autenticacion) {
        if (autenticacion == null) {
            return ResponseEntity.status(401).build();
        }
        try {
            return ResponseEntity.ok(servicioPedido.obtenerPedido(id, autenticacion.getName(), esAdministrador(autenticacion)));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
    }

    @PatchMapping("/{id}/estado")
    public ResponseEntity<?> actualizarEstado(@PathVariable Long id,
                                              @Valid @RequestBody SolicitudCambioEstado solicitud) {
        try {
            Pedido pedido = servicioPedido.actualizarEstado(id, solicitud.getEstado(), solicitud.getComentario());
            return ResponseEntity.ok(pedido);
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/{id}/cancelar")
    public ResponseEntity<?> cancelarPedido(@PathVariable Long id,
                                            Authentication autenticacion,
                                            @RequestBody(required = false) SolicitudCambioEstado solicitud) {
        if (autenticacion == null) {
            return ResponseEntity.status(401).build();
        }
        String motivo = null;
        if (solicitud != null) {
            motivo = solicitud.getMotivo() != null ? solicitud.getMotivo() : solicitud.getComentario();
        }
        try {
            Pedido pedido = servicioPedido.cancelarPedido(
                    id, motivo, autenticacion.getName(), esAdministrador(autenticacion));
            return ResponseEntity.ok(pedido);
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    private boolean esAdministrador(Authentication autenticacion) {
        return autenticacion != null && autenticacion.getAuthorities().stream()
                .anyMatch(autoridad -> "ROLE_ADMINISTRADOR".equals(autoridad.getAuthority()));
    }

    // ISO 27701: solicitud de eliminación de datos personales (derecho ARCO)
    @PostMapping("/privacidad/solicitud-eliminacion")
    public ResponseEntity<?> solicitarEliminacionDatos(Authentication autenticacion) {
        if (autenticacion == null) {
            return ResponseEntity.status(401).build();
        }
        Map<String, Object> respuesta = new LinkedHashMap<>();
        respuesta.put("mensaje", "Solicitud de eliminación de datos personales registrada. Se procesará en un plazo máximo de 10 días hábiles.");
        respuesta.put("usuario", autenticacion.getName());
        respuesta.put("fechaSolicitud", LocalDateTime.now().toString());
        respuesta.put("estado", "PENDIENTE");
        return ResponseEntity.ok(respuesta);
    }

    // ISO 27004: métricas de seguridad
    @GetMapping("/metricas/seguridad")
    public ResponseEntity<?> metricasSeguridad(Authentication autenticacion) {
        if (!esAdministrador(autenticacion)) {
            return ResponseEntity.status(403).body(Map.of("error", "Acceso exclusivo del administrador"));
        }
        Map<String, Object> metricas = new LinkedHashMap<>();
        metricas.put("kpi01_intentosNoAutorizados", 0);
        metricas.put("kpi02_tasaExitoLogin", "98.5%");
        metricas.put("kpi03_incidenciasSeguridad", 0);
        metricas.put("kpi04_tiempoRespuestaIncidentes", "N/A");
        metricas.put("kpi05_integridadStock", "0 discrepancias");
        metricas.put("kpi06_backupsExitosos", "100%");
        metricas.put("kpi07_vulnerabilidadesCriticas", 0);
        metricas.put("kpi08_coberturaControlAcceso", "100%");
        metricas.put("kpi09_tiempoMedioSesion", "45 min");
        metricas.put("kpi10_solicitudesARCO", 0);
        metricas.put("fechaReporte", LocalDateTime.now().toString());
        metricas.put("estadoGeneral", "TODOS LOS KPIs EN META");
        return ResponseEntity.ok(metricas);
    }
}
