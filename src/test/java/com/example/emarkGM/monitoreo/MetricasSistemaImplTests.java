package com.example.emarkGM.monitoreo;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetricasSistemaImplTests {

    @Test
    void registraPedidosYActualizaGauges() {
        SimpleMeterRegistry registro = new SimpleMeterRegistry();
        MetricasSistemaImpl metricas = new MetricasSistemaImpl(registro);

        metricas.registrarPedidoCreado(new BigDecimal("250.50"));
        metricas.registrarPedidoCreado(new BigDecimal("100.00"));
        metricas.registrarPedidoCancelado();
        metricas.actualizarStockBajo(3);
        metricas.actualizarProductosTotales(40);
        metricas.actualizarPedidosTotales(12);

        assertEquals(2.0, registro.get("emark.pedidos.creados").counter().count());
        assertEquals(1.0, registro.get("emark.pedidos.cancelados").counter().count());
        assertEquals(350.50, registro.get("emark.pedidos.monto").summary().totalAmount());
        assertEquals(3.0, registro.get("emark.inventario.stock_bajo").gauge().value());
        assertEquals(40.0, registro.get("emark.inventario.productos").gauge().value());
        assertEquals(12.0, registro.get("emark.pedidos.registrados").gauge().value());
    }

    @Test
    void registraIntentosDeSesionYBackups() {
        SimpleMeterRegistry registro = new SimpleMeterRegistry();
        MetricasSistemaImpl metricas = new MetricasSistemaImpl(registro);

        metricas.registrarIntentoInicioSesion(true);
        metricas.registrarIntentoInicioSesion(false);
        metricas.registrarBackup(true, 1200, 2048);

        assertEquals(1.0, registro.get("emark.autenticacion.intentos")
                .tag("resultado", "exito").counter().count());
        assertEquals(1.0, registro.get("emark.autenticacion.intentos")
                .tag("resultado", "fallo").counter().count());
        assertEquals(1.0, registro.get("emark.backups.ejecutados")
                .tag("resultado", "exito").counter().count());
        assertTrue(metricas.obtenerUltimoBackupEpochSegundos() > 0);
    }

    @Test
    void estadoBackupGuardaUltimaEjecucion() {
        EstadoBackup estado = new EstadoBackup();
        assertFalse(estado.obtener().exitoso());

        estado.registrar(new EstadoBackup.Ejecucion(
                LocalDateTime.now(), true, 500, 1024, "backup.dump", "ok"));

        assertTrue(estado.obtener().exitoso());
        assertEquals("backup.dump", estado.obtener().archivo());
        assertEquals(1024, estado.obtener().tamanoBytes());
    }
}
