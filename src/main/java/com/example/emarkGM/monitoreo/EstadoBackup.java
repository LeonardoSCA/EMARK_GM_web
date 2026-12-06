package com.example.emarkGM.monitoreo;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Guarda en memoria el resultado de la última ejecución de backup.
 *
 * <p>Se utiliza para el endpoint de salud y para los reportes periódicos.
 * La fuente de verdad definitiva son los archivos de backup en disco.</p>
 */
@Component
public class EstadoBackup {

    public record Ejecucion(
            LocalDateTime fecha,
            boolean exitoso,
            long duracionMs,
            long tamanoBytes,
            String archivo,
            String mensaje
    ) {
        public static Ejecucion pendiente() {
            return new Ejecucion(LocalDateTime.now(), false, 0, 0, null,
                    "Aún no se ha ejecutado ningún backup en este proceso");
        }
    }

    private final AtomicReference<Ejecucion> ultima = new AtomicReference<>(Ejecucion.pendiente());

    public void registrar(Ejecucion ejecucion) {
        ultima.set(ejecucion);
    }

    public Ejecucion obtener() {
        return ultima.get();
    }
}
