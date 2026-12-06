package com.example.emarkGM.modelo.servicio;

import com.example.emarkGM.modelo.entidad.Pedido;
import com.example.emarkGM.modelo.respuesta.RespuestaConfirmacionPedido;
import com.example.emarkGM.modelo.solicitud.SolicitudCompra;

import java.util.List;

public interface ServicioPedido {
    RespuestaConfirmacionPedido procesarCompra(String correoUsuario, SolicitudCompra solicitud);

    List<Pedido> obtenerPedidosPorUsuario(String correoUsuario);

    List<Pedido> obtenerTodosLosPedidos();

    Pedido obtenerPedido(Long idPedido, String correoUsuario, boolean esAdministrador);

    Pedido actualizarEstado(Long idPedido, String nuevoEstado, String comentario);

    Pedido cancelarPedido(Long idPedido, String motivo, String correoUsuario, boolean esAdministrador);
}
