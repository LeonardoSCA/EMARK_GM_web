package com.example.emarkGM.controlador.api;

import com.example.emarkGM.mantenimiento.ResultadoBackup;
import com.example.emarkGM.mantenimiento.ServicioBackup;
import com.example.emarkGM.mantenimiento.ServicioMantenimiento;
import com.example.emarkGM.monitoreo.EstadoBackup;
import com.example.emarkGM.monitoreo.MetricasSistema;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Operaciones de mantenimiento y consulta de monitoreo para administradores.
 *
 * <p>Permite disparar manualmente un backup o un reporte sin esperar al cron,
 * y consultar el estado operativo del sistema.</p>
 */
@RestController
@RequestMapping("/api/mantenimiento")
public class ControladorMantenimiento {

    private final ServicioBackup servicioBackup;
    private final ServicioMantenimiento servicioMantenimiento;
    private final EstadoBackup estadoBackup;
    private final MetricasSistema metricasSistema;

    public ControladorMantenimiento(ServicioBackup servicioBackup,
                                    ServicioMantenimiento servicioMantenimiento,
                                    EstadoBackup estadoBackup,
                                    MetricasSistema metricasSistema) {
        this.servicioBackup = servicioBackup;
        this.servicioMantenimiento = servicioMantenimiento;
        this.estadoBackup = estadoBackup;
        this.metricasSistema = metricasSistema;
    }

    @GetMapping("/estado")
    public ResponseEntity<?> estado(Authentication autenticacion) {
        if (!esAdministrador(autenticacion)) {
            return ResponseEntity.status(403).body(Map.of("error", "Acceso exclusivo del administrador"));
        }

        List<String> backups = servicioBackup.listarBackups().stream()
                .map(Path::getFileName)
                .map(Path::toString)
                .toList();

        Map<String, Object> estado = new LinkedHashMap<>();
        estado.put("ultimoBackup", estadoBackup.obtener());
        estado.put("backupsDisponibles", backups.size());
        estado.put("backups", backups);
        estado.put("indicadores", servicioMantenimiento.actualizarIndicadores());
        estado.put("metricas", metricasSistema.resumen());
        return ResponseEntity.ok(estado);
    }

    @PostMapping("/backup")
    public ResponseEntity<?> ejecutarBackup(Authentication autenticacion) {
        if (!esAdministrador(autenticacion)) {
            return ResponseEntity.status(403).body(Map.of("error", "Acceso exclusivo del administrador"));
        }
        ResultadoBackup resultado = servicioBackup.ejecutarBackup();
        return resultado.exitoso()
                ? ResponseEntity.ok(resultado)
                : ResponseEntity.internalServerError().body(resultado);
    }

    @PostMapping("/reporte")
    public ResponseEntity<?> generarReporte(Authentication autenticacion) {
        if (!esAdministrador(autenticacion)) {
            return ResponseEntity.status(403).body(Map.of("error", "Acceso exclusivo del administrador"));
        }
        Path archivo = servicioMantenimiento.generarReporteMetricas();
        return ResponseEntity.ok(Map.of("archivo", archivo.toString(), "mensaje", "Reporte generado correctamente"));
    }

    @PostMapping("/limpieza")
    public ResponseEntity<?> ejecutarLimpieza(Authentication autenticacion) {
        if (!esAdministrador(autenticacion)) {
            return ResponseEntity.status(403).body(Map.of("error", "Acceso exclusivo del administrador"));
        }
        int logsEliminados = servicioMantenimiento.limpiarLogsAntiguos();
        int backupsEliminados = servicioBackup.limpiarBackupsAntiguos();
        return ResponseEntity.ok(Map.of(
                "logsEliminados", logsEliminados,
                "backupsEliminados", backupsEliminados,
                "mensaje", "Limpieza ejecutada correctamente"));
    }

    private boolean esAdministrador(Authentication autenticacion) {
        return autenticacion != null && autenticacion.getAuthorities().stream()
                .anyMatch(autoridad -> "ROLE_ADMINISTRADOR".equals(autoridad.getAuthority()));
    }
}
