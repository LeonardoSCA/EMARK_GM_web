package com.example.emarkGM.mantenimiento;

import com.example.emarkGM.controlador.config.FiltroCorrelacion;
import com.example.emarkGM.monitoreo.MetricasSistema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.Map;

/**
 * Cron jobs del sistema Emark GM.
 *
 * <p>Todas las tareas son idempotentes y capturan sus propias excepciones para
 * que un fallo puntual no detenga las ejecuciones futuras. Cada ejecución se
 * registra con un identificador de correlación propio ({@code cron-*}),
 * facilitando su búsqueda en los logs estructurados.</p>
 */
@Component
@Conditional(CondicionMantenimientoHabilitado.class)
public class TareasProgramadas {

    private static final Logger log = LoggerFactory.getLogger(TareasProgramadas.class);
    private static final String ZONA = "${mantenimiento.zona-horaria:America/Lima}";

    private final ServicioBackup servicioBackup;
    private final ServicioMantenimiento servicioMantenimiento;
    private final MetricasSistema metricasSistema;

    public TareasProgramadas(ServicioBackup servicioBackup,
                             ServicioMantenimiento servicioMantenimiento,
                             MetricasSistema metricasSistema) {
        this.servicioBackup = servicioBackup;
        this.servicioMantenimiento = servicioMantenimiento;
        this.metricasSistema = metricasSistema;
    }

    /**
     * Backup automático de PostgreSQL. Por defecto todos los días a las 02:00.
     */
    @Scheduled(cron = "${mantenimiento.backup.cron:0 0 2 * * *}", zone = ZONA)
    public void ejecutarBackupProgramado() {
        conCorrelacion("cron-backup", () -> {
            log.info("CRON backup: iniciando ejecución programada");
            ResultadoBackup resultado = servicioBackup.ejecutarBackup();
            if (resultado.exitoso()) {
                log.info("CRON backup: finalizado correctamente archivo={} tamanoBytes={} duracionMs={}",
                        resultado.archivo(), resultado.tamanoBytes(), resultado.duracionMs());
            } else {
                log.error("CRON backup: falló la ejecución: {}", resultado.mensaje());
            }
        });
    }

    /**
     * Limpieza de logs y backups antiguos. Por defecto todos los días a las 03:30.
     */
    @Scheduled(cron = "${mantenimiento.limpieza.cron:0 30 3 * * *}", zone = ZONA)
    public void ejecutarLimpiezaProgramada() {
        conCorrelacion("cron-limpieza", () -> {
            log.info("CRON limpieza: iniciando retención de logs y backups");
            int logsEliminados = servicioMantenimiento.limpiarLogsAntiguos();
            int backupsEliminados = servicioBackup.limpiarBackupsAntiguos();
            log.info("CRON limpieza: finalizada logsEliminados={} backupsEliminados={}",
                    logsEliminados, backupsEliminados);
        });
    }

    /**
     * Verificación diaria de stock bajo. Por defecto todos los días a las 08:00.
     */
    @Scheduled(cron = "${mantenimiento.stock.cron:0 0 8 * * *}", zone = ZONA)
    public void verificarStockProgramado() {
        conCorrelacion("cron-stock", () -> {
            log.info("CRON stock: verificando inventario");
            long stockBajo = servicioMantenimiento.verificarStockBajo();
            log.info("CRON stock: finalizada verificación productosStockBajo={}", stockBajo);
        });
    }

    /**
     * Reporte horario de métricas en JSON. Por defecto cada hora en punto.
     */
    @Scheduled(cron = "${mantenimiento.reporte.cron:0 0 * * * *}", zone = ZONA)
    public void generarReporteProgramado() {
        conCorrelacion("cron-reporte", () -> {
            log.info("CRON reporte: generando reporte de métricas");
            Path archivo = servicioMantenimiento.generarReporteMetricas();
            log.info("CRON reporte: finalizado archivo={}", archivo);
        });
    }

    /**
     * Inicializa los indicadores de inventario al arrancar la aplicación.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void inicializarIndicadores() {
        conCorrelacion("arranque-indicadores", () -> {
            try {
                Map<String, Object> indicadores = servicioMantenimiento.actualizarIndicadores();
                log.info("Indicadores iniciales calculados: {}", indicadores);
            } catch (Exception excepcion) {
                log.warn("No se pudieron calcular los indicadores iniciales: {}", excepcion.getMessage());
            }
        });
    }

    private void conCorrelacion(String nombreTarea, Runnable tarea) {
        MDC.put(FiltroCorrelacion.CLAVE_MDC_CORRELACION, nombreTarea + "-" + System.currentTimeMillis());
        try {
            tarea.run();
        } catch (Exception excepcion) {
            log.error("La tarea programada {} falló", nombreTarea, excepcion);
            if ("cron-backup".equals(nombreTarea)) {
                metricasSistema.registrarBackup(false, 0, 0);
            }
        } finally {
            MDC.remove(FiltroCorrelacion.CLAVE_MDC_CORRELACION);
        }
    }
}
