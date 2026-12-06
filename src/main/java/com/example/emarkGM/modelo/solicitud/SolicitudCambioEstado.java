package com.example.emarkGM.modelo.solicitud;

import jakarta.validation.constraints.Size;

/**
 * Solicitud usada para cambiar el estado de un pedido o registrar el
 * motivo de su cancelación.
 */
public class SolicitudCambioEstado {
    @Size(max = 30, message = "El estado no puede superar 30 caracteres")
    private String estado;

    @Size(max = 500, message = "El comentario no puede superar 500 caracteres")
    private String comentario;

    @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
    private String motivo;

    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }

    public String getComentario() { return comentario; }
    public void setComentario(String comentario) { this.comentario = comentario; }

    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
}
