package com.example.emarkGM.mantenimiento;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * Habilita la programación de tareas de mantenimiento y configura un pool
 * dedicado para que un backup largo no bloquee las demás tareas.
 */
@Configuration
@EnableScheduling
@Conditional(CondicionMantenimientoHabilitado.class)
public class ConfiguracionTareas {

    private static final Logger log = LoggerFactory.getLogger(ConfiguracionTareas.class);

    @Bean
    public ThreadPoolTaskScheduler taskSchedulerMantenimiento() {
        ThreadPoolTaskScheduler planificador = new ThreadPoolTaskScheduler();
        planificador.setPoolSize(4);
        planificador.setThreadNamePrefix("emark-cron-");
        planificador.setWaitForTasksToCompleteOnShutdown(true);
        planificador.setAwaitTerminationSeconds(30);
        planificador.setRemoveOnCancelPolicy(true);
        return planificador;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void registrarArranque() {
        log.info("Mantenimiento automático habilitado: backups, limpieza de logs, "
                + "verificación de stock y reportes de métricas programados por cron");
    }
}
