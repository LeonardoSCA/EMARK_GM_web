package com.example.emarkGM.mantenimiento;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Condición que habilita las tareas programadas solo cuando
 * {@code mantenimiento.habilitado=true} (valor por defecto).
 */
public class CondicionMantenimientoHabilitado implements Condition {

    @Override
    public boolean matches(ConditionContext contexto, AnnotatedTypeMetadata metadatos) {
        String valor = contexto.getEnvironment().getProperty("mantenimiento.habilitado", "true");
        return Boolean.parseBoolean(valor);
    }
}
