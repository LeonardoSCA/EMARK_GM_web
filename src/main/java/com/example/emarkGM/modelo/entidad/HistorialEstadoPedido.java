package com.example.emarkGM.modelo.entidad;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;

/**
 * Registro histórico de cada cambio de estado de un pedido.
 * Permite construir la línea de tiempo (estilo seguimiento de delivery)
 * que se muestra al cliente y al administrador.
 */
@Table("pedido_estados")
public class HistorialEstadoPedido {
    @Id
    private Long id;
    @Column("pedido_id")
    private Long pedidoId;
    private String estado;
    private String comentario;
    private LocalDateTime fecha;

    public HistorialEstadoPedido() {
        this.fecha = LocalDateTime.now();
    }

    public HistorialEstadoPedido(Long pedidoId, String estado, String comentario) {
        this.pedidoId = pedidoId;
        this.estado = estado;
        this.comentario = comentario;
        this.fecha = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getPedidoId() { return pedidoId; }
    public void setPedidoId(Long pedidoId) { this.pedidoId = pedidoId; }

    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }

    public String getComentario() { return comentario; }
    public void setComentario(String comentario) { this.comentario = comentario; }

    public LocalDateTime getFecha() { return fecha; }
    public void setFecha(LocalDateTime fecha) { this.fecha = fecha; }
}
