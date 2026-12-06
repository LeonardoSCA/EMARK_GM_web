package com.example.emarkGM.monitoreo;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Contrato de métricas de negocio y operación expuestas a Micrometer.
 *
 * <p>Los nombres siguen el prefijo {@code emark.} para agrupar los indicadores
 * propios de la tienda y poder relacionarlos con los KPIs documentados en
 * {@code docs/PLAN_MONITOREO.md}.</p>
 */
public interface MetricasSistema {

    void registrarPedidoCreado(BigDecimal total);

    void registrarPedidoCancelado();

    void registrarIntentoInicioSesion(boolean exitoso);

    void registrarBackup(boolean exitoso, long duracionMs, long tamanoBytes);

    /** Restaura los gauges del último backup al detectar archivos existentes al arrancar. */
    void restaurarEstadoBackup(long epochSegundos, long tamanoBytes);

    void registrarReporteGenerado();

    void actualizarStockBajo(long cantidad);

    void actualizarProductosTotales(long total);

    void actualizarPedidosTotales(long total);

    long obtenerStockBajo();

    /** Instantánea legible de los indicadores en memoria (para reportes y API). */
    Map<String, Number> resumen();

    /** Fecha del último backup exitoso en segundos epoch, o 0 si no existe. */
    long obtenerUltimoBackupEpochSegundos();
}
