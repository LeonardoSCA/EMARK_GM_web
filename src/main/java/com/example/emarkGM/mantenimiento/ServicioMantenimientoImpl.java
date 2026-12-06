package com.example.emarkGM.mantenimiento;

import com.example.emarkGM.modelo.entidad.Producto;
import com.example.emarkGM.modelo.repositorio.RepositorioPedido;
import com.example.emarkGM.modelo.repositorio.RepositorioProducto;
import com.example.emarkGM.monitoreo.EstadoBackup;
import com.example.emarkGM.monitoreo.MetricasSistema;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Implementación de mantenimiento preventivo: limpieza de logs, verificación de
 * inventario y generación de reportes de métricas.
 */
@Service
public class ServicioMantenimientoImpl implements ServicioMantenimiento {

    private static final Logger log = LoggerFactory.getLogger(ServicioMantenimientoImpl.class);
    private static final DateTimeFormatter FORMATO_ARCHIVO = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final RepositorioProducto repositorioProducto;
    private final RepositorioPedido repositorioPedido;
    private final MetricasSistema metricasSistema;
    private final EstadoBackup estadoBackup;
    private final ObjectMapper objectMapper;

    @Value("${mantenimiento.stock.umbral:5}")
    private int umbralStockBajo;

    @Value("${mantenimiento.limpieza.logs-retencion-dias:30}")
    private int retencionLogsDias;

    @Value("${logging.file.name:logs/emark-gm.log}")
    private String archivoLog;

    @Value("${mantenimiento.reporte.directorio:logs/metricas}")
    private String directorioReportes;

    @Value("${mantenimiento.reporte.retencion-dias:7}")
    private int retencionReportesDias;

    public ServicioMantenimientoImpl(RepositorioProducto repositorioProducto,
                                     RepositorioPedido repositorioPedido,
                                     MetricasSistema metricasSistema,
                                     EstadoBackup estadoBackup,
                                     ObjectMapper objectMapper) {
        this.repositorioProducto = repositorioProducto;
        this.repositorioPedido = repositorioPedido;
        this.metricasSistema = metricasSistema;
        this.estadoBackup = estadoBackup;
        this.objectMapper = objectMapper;
    }

    @Override
    public int limpiarLogsAntiguos() {
        Path directorio = Paths.get(archivoLog).toAbsolutePath().getParent();
        if (directorio == null || !Files.isDirectory(directorio)) {
            log.debug("No existe el directorio de logs, no hay nada que limpiar: {}", directorio);
            return 0;
        }

        long limiteMillis = System.currentTimeMillis() - (Math.max(1, retencionLogsDias) * 24L * 60L * 60L * 1000L);
        int eliminados = 0;
        try (Stream<Path> archivos = Files.walk(directorio, 2)) {
            List<Path> candidatos = archivos
                    .filter(Files::isRegularFile)
                    .filter(this::esArchivoDeLog)
                    .filter(archivo -> fechaModificacion(archivo) < limiteMillis)
                    .toList();
            for (Path candidato : candidatos) {
                try {
                    Files.deleteIfExists(candidato);
                    eliminados++;
                    log.info("Log antiguo eliminado archivo={} retencionDias={}", candidato.getFileName(), retencionLogsDias);
                } catch (IOException excepcion) {
                    log.warn("No se pudo eliminar el log antiguo {}", candidato, excepcion);
                }
            }
        } catch (IOException excepcion) {
            log.warn("No se pudo revisar la retención de logs en {}", directorio, excepcion);
        }
        return eliminados;
    }

    @Override
    public long verificarStockBajo() {
        List<Producto> productos = new ArrayList<>();
        repositorioProducto.findAll().forEach(productos::add);

        List<Producto> conStockBajo = productos.stream()
                .filter(producto -> producto.getStock() != null && producto.getStock() <= umbralStockBajo)
                .toList();

        metricasSistema.actualizarProductosTotales(productos.size());
        metricasSistema.actualizarStockBajo(conStockBajo.size());

        if (!conStockBajo.isEmpty()) {
            String detalle = conStockBajo.stream()
                    .limit(10)
                    .map(producto -> producto.getNombre() + " (stock=" + producto.getStock() + ", id=" + producto.getId() + ")")
                    .reduce((a, b) -> a + "; " + b)
                    .orElse("");
            log.warn("Stock bajo detectado: {} productos con stock <= {}: {}", conStockBajo.size(), umbralStockBajo, detalle);
        } else {
            log.info("Verificación de inventario correcta: 0 productos con stock <= {}", umbralStockBajo);
        }
        return conStockBajo.size();
    }

    @Override
    public Map<String, Object> actualizarIndicadores() {
        long productos = repositorioProducto.count();
        long pedidos = repositorioPedido.count();
        long stockBajo = verificarStockBajo();

        metricasSistema.actualizarProductosTotales(productos);
        metricasSistema.actualizarPedidosTotales(pedidos);

        Map<String, Object> indicadores = new LinkedHashMap<>();
        indicadores.put("productosTotales", productos);
        indicadores.put("pedidosTotales", pedidos);
        indicadores.put("productosStockBajo", stockBajo);
        indicadores.put("umbralStockBajo", umbralStockBajo);
        return indicadores;
    }

    @Override
    public Path generarReporteMetricas() {
        try {
            Path directorio = Paths.get(directorioReportes).toAbsolutePath().normalize();
            Files.createDirectories(directorio);

            Map<String, Object> reporte = new LinkedHashMap<>();
            reporte.put("aplicacion", "emark-gm");
            reporte.put("fecha", LocalDateTime.now().toString());
            reporte.put("uptimeSegundos", ManagementFactory.getRuntimeMXBean().getUptime());
            reporte.put("indicadores", actualizarIndicadores());
            reporte.put("metricasProceso", metricasSistema.resumen());
            reporte.put("ultimoBackup", estadoBackup.obtener());

            String nombre = "metricas_" + LocalDateTime.now().format(FORMATO_ARCHIVO) + ".json";
            Path archivo = directorio.resolve(nombre);
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(archivo.toFile(), reporte);
            metricasSistema.registrarReporteGenerado();
            limpiarReportesAntiguos(directorio);

            log.info("Reporte de métricas generado archivo={}", archivo);
            return archivo;
        } catch (IOException excepcion) {
            throw new IllegalStateException("No se pudo generar el reporte de métricas: " + excepcion.getMessage(), excepcion);
        }
    }

    private void limpiarReportesAntiguos(Path directorio) {
        long limiteMillis = System.currentTimeMillis()
                - (Math.max(1, retencionReportesDias) * 24L * 60L * 60L * 1000L);
        try (Stream<Path> archivos = Files.list(directorio)) {
            List<Path> candidatos = archivos
                    .filter(Files::isRegularFile)
                    .filter(archivo -> archivo.getFileName().toString().startsWith("metricas_"))
                    .filter(archivo -> fechaModificacion(archivo) < limiteMillis)
                    .toList();
            for (Path candidato : candidatos) {
                Files.deleteIfExists(candidato);
            }
        } catch (IOException excepcion) {
            log.warn("No se pudo aplicar la retención de reportes en {}", directorio, excepcion);
        }
    }

    private boolean esArchivoDeLog(Path archivo) {
        String nombre = archivo.getFileName().toString();
        return nombre.endsWith(".log") || nombre.endsWith(".log.gz");
    }

    private long fechaModificacion(Path archivo) {
        try {
            return Files.getLastModifiedTime(archivo).toMillis();
        } catch (IOException excepcion) {
            return Long.MAX_VALUE;
        }
    }
}
