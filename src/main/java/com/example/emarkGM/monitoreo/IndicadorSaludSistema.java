package com.example.emarkGM.monitoreo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.File;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Indicador de salud propio del negocio.
 *
 * <p>Complementa los indicadores estándar de Actuator (base de datos, disco,
 * ping) con información funcional del sistema: cantidad de productos, stock
 * bajo y estado del último backup. Se expone dentro de
 * {@code GET /actuator/health}.</p>
 */
@Component
public class IndicadorSaludSistema implements HealthIndicator {

    private static final Logger log = LoggerFactory.getLogger(IndicadorSaludSistema.class);
    private static final int HORAS_MAXIMAS_SIN_BACKUP = 48;

    private final JdbcTemplate jdbcTemplate;
    private final EstadoBackup estadoBackup;

    @Value("${mantenimiento.stock.umbral:5}")
    private int umbralStockBajo;

    @Value("${mantenimiento.backup.directorio:backups}")
    private String directorioBackup;

    public IndicadorSaludSistema(JdbcTemplate jdbcTemplate, EstadoBackup estadoBackup) {
        this.jdbcTemplate = jdbcTemplate;
        this.estadoBackup = estadoBackup;
    }

    @Override
    public Health health() {
        Map<String, Object> detalles = new LinkedHashMap<>();
        try {
            Integer validacion = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            Long productos = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM productos", Long.class);
            Long stockBajo = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM productos WHERE stock <= ?", Long.class, umbralStockBajo);
            Long pedidos = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pedidos", Long.class);

            detalles.put("baseDatos", "CONECTADA");
            detalles.put("validacionConsulta", validacion);
            detalles.put("productos", productos);
            detalles.put("pedidos", pedidos);
            detalles.put("umbralStockBajo", umbralStockBajo);
            detalles.put("productosStockBajo", stockBajo);
            detalles.put("espacioLibreBackupsMb", espacioLibreMb());
            detalles.put("backup", describirBackup());
        } catch (Exception excepcion) {
            log.error("La verificación de salud no pudo consultar la base de datos", excepcion);
            return Health.down(excepcion)
                    .withDetail("baseDatos", "NO DISPONIBLE")
                    .withDetail("mensaje", excepcion.getMessage())
                    .build();
        }

        return Health.up().withDetails(detalles).build();
    }

    private Map<String, Object> describirBackup() {
        EstadoBackup.Ejecucion ultima = estadoBackup.obtener();
        Map<String, Object> descripcion = new LinkedHashMap<>();
        descripcion.put("ultimoEstado", ultima.exitoso() ? "EXITOSO" : "FALLIDO/PENDIENTE");
        descripcion.put("archivo", ultima.archivo());
        descripcion.put("tamanoBytes", ultima.tamanoBytes());
        descripcion.put("duracionMs", ultima.duracionMs());
        descripcion.put("mensaje", ultima.mensaje());

        if (ultima.fecha() == null) {
            descripcion.put("alerta", "SIN_BACKUP_REGISTRADO");
            return descripcion;
        }

        long horas = Duration.between(ultima.fecha(), LocalDateTime.now()).toHours();
        descripcion.put("fecha", ultima.fecha().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        descripcion.put("horasDesdeUltimoBackup", horas);
        if (!ultima.exitoso()) {
            descripcion.put("alerta", "ULTIMO_BACKUP_FALLIDO");
        } else if (horas > HORAS_MAXIMAS_SIN_BACKUP) {
            descripcion.put("alerta", "BACKUP_ATRASADO");
        } else {
            descripcion.put("alerta", "NINGUNA");
        }
        return descripcion;
    }

    private long espacioLibreMb() {
        File directorio = new File(directorioBackup);
        if (!directorio.exists()) {
            directorio = new File(".");
        }
        return directorio.getUsableSpace() / (1024 * 1024);
    }
}
