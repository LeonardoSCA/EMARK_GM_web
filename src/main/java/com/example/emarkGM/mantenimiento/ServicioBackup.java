package com.example.emarkGM.mantenimiento;

import java.nio.file.Path;
import java.util.List;

/**
 * Contrato del servicio de backup de la base de datos PostgreSQL.
 */
public interface ServicioBackup {

    /**
     * Ejecuta un backup lógico con {@code pg_dump} y aplica la retención configurada.
     */
    ResultadoBackup ejecutarBackup();

    /**
     * Elimina los archivos de backup más antiguos que la retención configurada.
     *
     * @return cantidad de archivos eliminados
     */
    int limpiarBackupsAntiguos();

    /**
     * Lista los backups disponibles, del más reciente al más antiguo.
     */
    List<Path> listarBackups();
}
