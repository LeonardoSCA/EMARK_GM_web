package com.example.emarkGM.mantenimiento;

/**
 * Resultado de una ejecución de backup de base de datos.
 */
public record ResultadoBackup(
        boolean exitoso,
        String archivo,
        long tamanoBytes,
        long duracionMs,
        String mensaje
) {
    public static ResultadoBackup fallido(String mensaje, long duracionMs) {
        return new ResultadoBackup(false, null, 0, duracionMs, mensaje);
    }
}
