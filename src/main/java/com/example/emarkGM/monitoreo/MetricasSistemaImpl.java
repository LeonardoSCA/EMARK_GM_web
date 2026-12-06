package com.example.emarkGM.monitoreo;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Implementación de métricas de negocio respaldada por Micrometer.
 *
 * <p>Las métricas se publican automáticamente en:
 * <ul>
 *   <li>{@code /actuator/metrics} para consulta puntual (solo administrador).</li>
 *   <li>{@code /actuator/prometheus} para recolección por Prometheus.</li>
 * </ul>
 */
@Component
public class MetricasSistemaImpl implements MetricasSistema {

    private final MeterRegistry registro;

    private final AtomicLong stockBajo = new AtomicLong();
    private final AtomicLong productosTotales = new AtomicLong();
    private final AtomicLong pedidosTotales = new AtomicLong();
    private final AtomicLong ultimoBackupEpoch = new AtomicLong();
    private final AtomicLong ultimoTamanoBackup = new AtomicLong();

    private final Counter pedidosCreados;
    private final Counter pedidosCancelados;
    private final DistributionSummary montoPedidos;
    private final Counter iniciosSesionExitosos;
    private final Counter iniciosSesionFallidos;
    private final Counter backupsExitosos;
    private final Counter backupsFallidos;
    private final Timer duracionBackup;
    private final Counter reportesGenerados;

    public MetricasSistemaImpl(MeterRegistry registro) {
        this.registro = registro;

        this.pedidosCreados = Counter.builder("emark.pedidos.creados")
                .description("Número de pedidos creados correctamente")
                .register(registro);
        this.pedidosCancelados = Counter.builder("emark.pedidos.cancelados")
                .description("Número de pedidos cancelados")
                .register(registro);
        this.montoPedidos = DistributionSummary.builder("emark.pedidos.monto")
                .description("Monto total de los pedidos registrados")
                .baseUnit("soles")
                .register(registro);
        this.iniciosSesionExitosos = Counter.builder("emark.autenticacion.intentos")
                .description("Intentos de inicio de sesión")
                .tag("resultado", "exito")
                .register(registro);
        this.iniciosSesionFallidos = Counter.builder("emark.autenticacion.intentos")
                .description("Intentos de inicio de sesión")
                .tag("resultado", "fallo")
                .register(registro);
        this.backupsExitosos = Counter.builder("emark.backups.ejecutados")
                .description("Ejecuciones de backup")
                .tag("resultado", "exito")
                .register(registro);
        this.backupsFallidos = Counter.builder("emark.backups.ejecutados")
                .description("Ejecuciones de backup")
                .tag("resultado", "fallo")
                .register(registro);
        this.duracionBackup = Timer.builder("emark.backups.duracion")
                .description("Duración de la ejecución del backup")
                .register(registro);
        this.reportesGenerados = Counter.builder("emark.reportes.generados")
                .description("Reportes periódicos de métricas generados")
                .register(registro);

        Gauge.builder("emark.inventario.stock_bajo", stockBajo, AtomicLong::doubleValue)
                .description("Productos con stock igual o menor al umbral configurado")
                .register(registro);
        Gauge.builder("emark.inventario.productos", productosTotales, AtomicLong::doubleValue)
                .description("Total de productos registrados en el catálogo")
                .register(registro);
        Gauge.builder("emark.pedidos.registrados", pedidosTotales, AtomicLong::doubleValue)
                .description("Total de pedidos registrados en el sistema")
                .register(registro);
        Gauge.builder("emark.backups.ultimo_exito", ultimoBackupEpoch, AtomicLong::doubleValue)
                .description("Fecha epoch en segundos del último backup exitoso")
                .baseUnit("segundos")
                .register(registro);
        Gauge.builder("emark.backups.ultimo_tamano_bytes", ultimoTamanoBackup, AtomicLong::doubleValue)
                .description("Tamaño del último backup exitoso")
                .baseUnit("bytes")
                .register(registro);
    }

    @Override
    public void registrarPedidoCreado(BigDecimal total) {
        pedidosCreados.increment();
        pedidosTotales.incrementAndGet();
        if (total != null) {
            montoPedidos.record(total.doubleValue());
        }
    }

    @Override
    public void registrarPedidoCancelado() {
        pedidosCancelados.increment();
    }

    @Override
    public void registrarIntentoInicioSesion(boolean exitoso) {
        if (exitoso) {
            iniciosSesionExitosos.increment();
        } else {
            iniciosSesionFallidos.increment();
        }
    }

    @Override
    public void registrarBackup(boolean exitoso, long duracionMs, long tamanoBytes) {
        duracionBackup.record(java.time.Duration.ofMillis(Math.max(0, duracionMs)));
        if (exitoso) {
            backupsExitosos.increment();
            ultimoBackupEpoch.set(System.currentTimeMillis() / 1000);
            ultimoTamanoBackup.set(tamanoBytes);
        } else {
            backupsFallidos.increment();
        }
    }

    @Override
    public void registrarReporteGenerado() {
        reportesGenerados.increment();
    }

    @Override
    public void restaurarEstadoBackup(long epochSegundos, long tamanoBytes) {
        ultimoBackupEpoch.set(Math.max(0, epochSegundos));
        ultimoTamanoBackup.set(Math.max(0, tamanoBytes));
    }

    @Override
    public void actualizarStockBajo(long cantidad) {
        stockBajo.set(Math.max(0, cantidad));
    }

    @Override
    public void actualizarProductosTotales(long total) {
        productosTotales.set(Math.max(0, total));
    }

    @Override
    public void actualizarPedidosTotales(long total) {
        pedidosTotales.set(Math.max(0, total));
    }

    @Override
    public long obtenerStockBajo() {
        return stockBajo.get();
    }

    @Override
    public Map<String, Number> resumen() {
        Map<String, Number> resumen = new LinkedHashMap<>();
        resumen.put("pedidosCreados", pedidosCreados.count());
        resumen.put("pedidosCancelados", pedidosCancelados.count());
        resumen.put("montoPedidosSoles", montoPedidos.totalAmount());
        resumen.put("iniciosSesionExitosos", iniciosSesionExitosos.count());
        resumen.put("iniciosSesionFallidos", iniciosSesionFallidos.count());
        resumen.put("backupsExitosos", backupsExitosos.count());
        resumen.put("backupsFallidos", backupsFallidos.count());
        resumen.put("reportesGenerados", reportesGenerados.count());
        resumen.put("productosStockBajo", stockBajo.get());
        resumen.put("productosTotales", productosTotales.get());
        resumen.put("pedidosTotales", pedidosTotales.get());
        resumen.put("ultimoBackupEpochSegundos", ultimoBackupEpoch.get());
        resumen.put("ultimoBackupBytes", ultimoTamanoBackup.get());
        resumen.put("medidoresRegistrados", registro.getMeters().size());
        return resumen;
    }

    @Override
    public long obtenerUltimoBackupEpochSegundos() {
        return ultimoBackupEpoch.get();
    }
}
