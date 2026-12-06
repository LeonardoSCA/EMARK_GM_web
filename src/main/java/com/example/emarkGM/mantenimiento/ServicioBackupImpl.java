package com.example.emarkGM.mantenimiento;

import com.example.emarkGM.monitoreo.EstadoBackup;
import com.example.emarkGM.monitoreo.MetricasSistema;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Backup lógico de PostgreSQL mediante {@code pg_dump}.
 *
 * <p>Genera un archivo en formato personalizado ({@code .dump}), su checksum
 * SHA-256 y un archivo de metadatos JSON. Después de cada backup aplica la
 * política de retención configurada.</p>
 *
 * <p>El comando {@code pg_dump} debe estar instalado y accesible en el PATH o
 * indicarse explícitamente en {@code mantenimiento.backup.pg-dump}. La
 * contraseña se pasa únicamente por la variable de entorno {@code PGPASSWORD}
 * del proceso hijo, nunca por línea de comandos ni en los logs.</p>
 */
@Service
public class ServicioBackupImpl implements ServicioBackup {

    private static final Logger log = LoggerFactory.getLogger(ServicioBackupImpl.class);
    private static final Pattern PATRON_JDBC = Pattern.compile(
            "jdbc:postgresql://([^/:?#]+)(?::(\\d+))?/([^?;]+)");
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final MetricasSistema metricasSistema;
    private final EstadoBackup estadoBackup;
    private final ObjectMapper objectMapper;

    @Value("${spring.datasource.url}")
    private String urlJdbc;

    @Value("${spring.datasource.username}")
    private String usuarioBaseDatos;

    @Value("${spring.datasource.password:}")
    private String contrasenaBaseDatos;

    @Value("${mantenimiento.backup.directorio:backups}")
    private String directorioBackup;

    @Value("${mantenimiento.backup.retencion-dias:7}")
    private int retencionDias;

    @Value("${mantenimiento.backup.pg-dump:pg_dump}")
    private String comandoPgDump;

    @Value("${mantenimiento.backup.timeout-segundos:300}")
    private int timeoutSegundos;

    @Value("${mantenimiento.backup.habilitado:true}")
    private boolean backupHabilitado;

    public ServicioBackupImpl(MetricasSistema metricasSistema,
                              EstadoBackup estadoBackup,
                              ObjectMapper objectMapper) {
        this.metricasSistema = metricasSistema;
        this.estadoBackup = estadoBackup;
        this.objectMapper = objectMapper;
    }

    @Override
    public synchronized ResultadoBackup ejecutarBackup() {
        long inicio = System.currentTimeMillis();
        if (!backupHabilitado) {
            String mensaje = "El backup automático está deshabilitado por configuración";
            log.warn(mensaje);
            return ResultadoBackup.fallido(mensaje, 0);
        }

        try {
            DatosConexion datos = extraerDatosConexion();
            Path directorio = Paths.get(directorioBackup).toAbsolutePath().normalize();
            Files.createDirectories(directorio);

            String nombreArchivo = "emark_gm_" + LocalDateTime.now().format(FORMATO_FECHA) + ".dump";
            Path archivo = directorio.resolve(nombreArchivo);

            List<String> comando = List.of(
                    comandoPgDump,
                    "--host=" + datos.host(),
                    "--port=" + datos.puerto(),
                    "--username=" + datos.usuario(),
                    "--dbname=" + datos.baseDatos(),
                    "--format=custom",
                    "--no-owner",
                    "--no-privileges",
                    "--file=" + archivo
            );

            log.info("Iniciando backup PostgreSQL baseDatos={} host={} puerto={} archivo={}",
                    datos.baseDatos(), datos.host(), datos.puerto(), archivo);

            ProcessBuilder constructor = new ProcessBuilder(comando);
            constructor.redirectErrorStream(true);
            if (contrasenaBaseDatos != null && !contrasenaBaseDatos.isBlank()) {
                constructor.environment().put("PGPASSWORD", contrasenaBaseDatos);
            }
            constructor.environment().put("PGCONNECT_TIMEOUT", String.valueOf(Math.min(30, timeoutSegundos)));

            Process proceso = constructor.start();
            StringBuilder salida = consumirSalida(proceso);

            boolean termino = proceso.waitFor(timeoutSegundos, TimeUnit.SECONDS);
            if (!termino) {
                proceso.destroyForcibly();
                long duracion = System.currentTimeMillis() - inicio;
                String mensaje = "Timeout de backup tras " + timeoutSegundos + " segundos";
                log.error(mensaje);
                return registrarFallo(mensaje, duracion);
            }

            int codigo = proceso.exitValue();
            long duracion = System.currentTimeMillis() - inicio;
            if (codigo != 0) {
                String mensaje = "pg_dump terminó con código " + codigo + ": " + resumir(salida);
                log.error(mensaje);
                return registrarFallo(mensaje, duracion);
            }
            if (!Files.exists(archivo) || Files.size(archivo) == 0) {
                String mensaje = "pg_dump finalizó sin generar un archivo válido: " + archivo;
                log.error(mensaje);
                return registrarFallo(mensaje, duracion);
            }

            long tamano = Files.size(archivo);
            String checksum = calcularSha256(archivo);
            escribirChecksum(archivo, checksum);
            escribirMetadatos(archivo, datos, tamano, checksum, duracion);

            metricasSistema.registrarBackup(true, duracion, tamano);
            estadoBackup.registrar(new EstadoBackup.Ejecucion(
                    LocalDateTime.now(), true, duracion, tamano,
                    archivo.toString(), "Backup completado correctamente"));

            int eliminados = limpiarBackupsAntiguos();
            log.info("Backup completado archivo={} tamanoBytes={} duracionMs={} checksum={} backupsEliminados={}",
                    archivo.getFileName(), tamano, duracion, checksum, eliminados);

            return new ResultadoBackup(true, archivo.toString(), tamano, duracion,
                    "Backup completado correctamente");
        } catch (InterruptedException excepcion) {
            Thread.currentThread().interrupt();
            long duracion = System.currentTimeMillis() - inicio;
            log.error("Backup interrumpido", excepcion);
            return registrarFallo("Backup interrumpido: " + excepcion.getMessage(), duracion);
        } catch (Exception excepcion) {
            long duracion = System.currentTimeMillis() - inicio;
            log.error("No se pudo ejecutar el backup. Verifica que pg_dump esté instalado y accesible. "
                    + "Comando configurado: {}", comandoPgDump, excepcion);
            return registrarFallo("Error ejecutando backup: " + excepcion.getMessage(), duracion);
        }
    }

    @Override
    public int limpiarBackupsAntiguos() {
        Path directorio = Paths.get(directorioBackup).toAbsolutePath().normalize();
        if (!Files.isDirectory(directorio)) {
            return 0;
        }
        LocalDateTime limite = LocalDateTime.now().minusDays(Math.max(1, retencionDias));
        int eliminados = 0;
        try (Stream<Path> archivos = Files.list(directorio)) {
            List<Path> candidatos = archivos
                    .filter(Files::isRegularFile)
                    .filter(this::esArchivoDeBackup)
                    .filter(archivo -> {
                        try {
                            return Files.getLastModifiedTime(archivo).toInstant()
                                    .isBefore(limite.atZone(java.time.ZoneId.systemDefault()).toInstant());
                        } catch (IOException excepcion) {
                            return false;
                        }
                    })
                    .toList();
            for (Path candidato : candidatos) {
                try {
                    Files.deleteIfExists(candidato);
                    eliminados++;
                    log.info("Backup antiguo eliminado archivo={} retencionDias={}", candidato.getFileName(), retencionDias);
                } catch (IOException excepcion) {
                    log.warn("No se pudo eliminar el backup antiguo {}", candidato, excepcion);
                }
            }
        } catch (IOException excepcion) {
            log.warn("No se pudo revisar la retención de backups en {}", directorio, excepcion);
        }

        return eliminados;
    }

    /**
     * Al arrancar, detecta el backup más reciente en disco para que el estado de
     * salud y las métricas no reporten falsamente "sin backup".
     */
    @EventListener(ApplicationReadyEvent.class)
    public void detectarBackupExistente() {
        List<Path> backups = listarBackups();
        if (backups.isEmpty()) {
            log.info("No se encontraron backups previos en {}", directorioBackup);
            return;
        }
        Path ultimo = backups.get(0);
        try {
            long tamano = Files.size(ultimo);
            long epochSegundos = Files.getLastModifiedTime(ultimo).toInstant().getEpochSecond();
            LocalDateTime fecha = LocalDateTime.ofInstant(
                    Files.getLastModifiedTime(ultimo).toInstant(), java.time.ZoneId.systemDefault());
            metricasSistema.restaurarEstadoBackup(epochSegundos, tamano);
            estadoBackup.registrar(new EstadoBackup.Ejecucion(
                    fecha, true, 0, tamano, ultimo.toString(),
                    "Backup existente detectado al arrancar la aplicación"));
            log.info("Backup existente detectado archivo={} tamanoBytes={}", ultimo.getFileName(), tamano);
        } catch (IOException excepcion) {
            log.warn("No se pudo leer el backup existente {}", ultimo, excepcion);
        }
    }

    @Override
    public List<Path> listarBackups() {        Path directorio = Paths.get(directorioBackup).toAbsolutePath().normalize();
        if (!Files.isDirectory(directorio)) {
            return List.of();
        }
        try (Stream<Path> archivos = Files.list(directorio)) {
            return archivos
                    .filter(Files::isRegularFile)
                    .filter(archivo -> archivo.getFileName().toString().endsWith(".dump"))
                    .sorted(Comparator.comparingLong(this::fechaModificacion).reversed())
                    .toList();
        } catch (IOException excepcion) {
            log.warn("No se pudo listar los backups en {}", directorio, excepcion);
            return List.of();
        }
    }

    private ResultadoBackup registrarFallo(String mensaje, long duracion) {
        metricasSistema.registrarBackup(false, duracion, 0);
        estadoBackup.registrar(new EstadoBackup.Ejecucion(
                LocalDateTime.now(), false, duracion, 0, null, mensaje));
        return ResultadoBackup.fallido(mensaje, duracion);
    }

    private StringBuilder consumirSalida(Process proceso) {
        StringBuilder salida = new StringBuilder();
        Thread lector = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(proceso.getInputStream(), StandardCharsets.UTF_8))) {
                String linea;
                while ((linea = reader.readLine()) != null) {
                    salida.append(linea).append('\n');
                }
            } catch (IOException excepcion) {
                log.debug("Lectura de salida del proceso finalizada: {}", excepcion.getMessage());
            }
        }, "lector-salida-pg-dump");
        lector.setDaemon(true);
        lector.start();
        return salida;
    }

    private DatosConexion extraerDatosConexion() {
        Matcher matcher = PATRON_JDBC.matcher(urlJdbc);
        if (!matcher.find()) {
            throw new IllegalArgumentException("No se pudo interpretar spring.datasource.url: " + urlJdbc);
        }
        String host = matcher.group(1);
        String puerto = matcher.group(2) == null ? "5432" : matcher.group(2);
        String baseDatos = matcher.group(3);
        return new DatosConexion(host, puerto, usuarioBaseDatos, baseDatos);
    }

    private String calcularSha256(Path archivo) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (var entrada = Files.newInputStream(archivo);
             var salida = new java.security.DigestInputStream(entrada, digest)) {
            byte[] buffer = new byte[8192];
            while (salida.read(buffer) != -1) {
                // consumir el archivo para alimentar el digest
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private void escribirChecksum(Path archivo, String checksum) throws IOException {
        Path checksumPath = Paths.get(archivo + ".sha256");
        Files.writeString(checksumPath, checksum + "  " + archivo.getFileName() + System.lineSeparator(),
                StandardCharsets.UTF_8);
    }

    private void escribirMetadatos(Path archivo, DatosConexion datos, long tamano,
                                   String checksum, long duracion) throws IOException {
        Map<String, Object> metadatos = new LinkedHashMap<>();
        metadatos.put("aplicacion", "emark-gm");
        metadatos.put("fecha", LocalDateTime.now().toString());
        metadatos.put("baseDatos", datos.baseDatos());
        metadatos.put("host", datos.host());
        metadatos.put("puerto", datos.puerto());
        metadatos.put("archivo", archivo.getFileName().toString());
        metadatos.put("tamanoBytes", tamano);
        metadatos.put("sha256", checksum);
        metadatos.put("duracionMs", duracion);
        metadatos.put("formato", "pg_dump-custom");
        Path metadatosPath = Paths.get(archivo + ".json");
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(metadatosPath.toFile(), metadatos);
    }

    private boolean esArchivoDeBackup(Path archivo) {
        String nombre = archivo.getFileName().toString();
        return nombre.endsWith(".dump") || nombre.endsWith(".dump.sha256") || nombre.endsWith(".dump.json");
    }

    private long fechaModificacion(Path archivo) {
        try {
            return Files.getLastModifiedTime(archivo).toMillis();
        } catch (IOException excepcion) {
            return 0L;
        }
    }

    private String resumir(StringBuilder salida) {
        String texto = salida == null ? "" : salida.toString().trim();
        if (texto.isBlank()) {
            return "sin salida del comando";
        }
        return texto.length() > 500 ? texto.substring(0, 500) + "…" : texto;
    }

    private record DatosConexion(String host, String puerto, String usuario, String baseDatos) {
    }
}
