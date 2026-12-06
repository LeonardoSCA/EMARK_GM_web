package com.example.emarkGM.mantenimiento;

import java.nio.file.Path;
import java.util.Map;

/**
 * Tareas de mantenimiento preventivo ejecutables manualmente o por cron.
 */
public interface ServicioMantenimiento {

    /** Elimina archivos de log más antiguos que la retención configurada. */
    int limpiarLogsAntiguos();

    /** Recalcula y publica los indicadores de inventario; devuelve el stock bajo. */
    long verificarStockBajo();

    /** Recalcula contadores globales y devuelve una instantánea de indicadores. */
    Map<String, Object> actualizarIndicadores();

    /** Genera un reporte JSON con métricas del sistema y aplica retención. */
    Path generarReporteMetricas();
}
