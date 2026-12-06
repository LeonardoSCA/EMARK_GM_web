package com.example.emarkGM.modelo.servicio;

import com.example.emarkGM.modelo.entidad.DetallePedido;
import com.example.emarkGM.modelo.entidad.HistorialEstadoPedido;
import com.example.emarkGM.modelo.entidad.Pedido;
import com.example.emarkGM.modelo.entidad.Usuario;
import com.example.emarkGM.modelo.repositorio.RepositorioHistorialPedido;
import com.example.emarkGM.modelo.repositorio.RepositorioPedido;
import com.example.emarkGM.modelo.repositorio.RepositorioProducto;
import com.example.emarkGM.modelo.repositorio.RepositorioUsuario;
import com.example.emarkGM.modelo.respuesta.RespuestaConfirmacionPedido;
import com.example.emarkGM.modelo.solicitud.SolicitudCompra;
import com.example.emarkGM.monitoreo.MetricasSistema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class ServicioPedidoImpl implements ServicioPedido {

    private static final Logger log = LoggerFactory.getLogger(ServicioPedidoImpl.class);

    public static final String ESTADO_PENDIENTE = "PENDIENTE";
    public static final String ESTADO_CONFIRMADO = "CONFIRMADO";
    public static final String ESTADO_EN_PREPARACION = "EN_PREPARACION";
    public static final String ESTADO_EN_CAMINO = "EN_CAMINO";
    public static final String ESTADO_ENTREGADO = "ENTREGADO";
    public static final String ESTADO_CANCELADO = "CANCELADO";

    private static final Set<String> ESTADOS_VALIDOS = Set.of(
            ESTADO_PENDIENTE, ESTADO_CONFIRMADO, ESTADO_EN_PREPARACION,
            ESTADO_EN_CAMINO, ESTADO_ENTREGADO, ESTADO_CANCELADO
    );

    private static final List<String> ESTADOS_QUE_PERMITEN_CANCELAR_CLIENTE = List.of(
            ESTADO_PENDIENTE, ESTADO_CONFIRMADO, ESTADO_EN_PREPARACION
    );

    private final RepositorioPedido repositorioPedido;
    private final RepositorioProducto repositorioProducto;
    private final RepositorioUsuario repositorioUsuario;
    private final RepositorioHistorialPedido repositorioHistorial;
    private final MetricasSistema metricasSistema;

    public ServicioPedidoImpl(RepositorioPedido repositorioPedido,
                              RepositorioProducto repositorioProducto,
                              RepositorioUsuario repositorioUsuario,
                              RepositorioHistorialPedido repositorioHistorial,
                              MetricasSistema metricasSistema) {
        this.repositorioPedido = repositorioPedido;
        this.repositorioProducto = repositorioProducto;
        this.repositorioUsuario = repositorioUsuario;
        this.repositorioHistorial = repositorioHistorial;
        this.metricasSistema = metricasSistema;
    }

    @Override
    @Transactional
    public RespuestaConfirmacionPedido procesarCompra(String correoUsuario, SolicitudCompra solicitud) {
        log.debug("Procesando compra usuario={} items={}", enmascararCorreo(correoUsuario),
                solicitud.getItems() == null ? 0 : solicitud.getItems().size());
        Usuario usuario = null;
        if (correoUsuario != null && !correoUsuario.isBlank()) {
            usuario = repositorioUsuario.findByCorreo(correoUsuario).orElse(null);
        }

        Pedido pedido = new Pedido();
        if (usuario != null) {
            pedido.setUsuarioId(usuario.getId());
        }
        pedido.setNombreCliente(solicitud.getNombreCliente());
        pedido.setDocumentoCliente(solicitud.getDocumentoCliente());
        pedido.setTipoEntrega(solicitud.getTipoEntrega());
        pedido.setMetodoPago(solicitud.getMetodoPago());
        pedido.setDireccion(solicitud.getDireccion());
        pedido.setCostoEnvio(solicitud.getCostoEnvio());
        pedido.setSubtotal(solicitud.getSubtotal());
        pedido.setIgv(solicitud.getIgv());
        pedido.setTotal(solicitud.getTotal());
        pedido.setEstado(ESTADO_PENDIENTE);
        pedido.setFechaCreacion(LocalDateTime.now());

        // Datos simulados de seguimiento. En producción llegarían desde la
        // pasarela de pago y el operador logístico.
        pedido.setCodigoSeguimiento(generarCodigoSeguimiento());
        pedido.setTransportista(esEntregaLocal(solicitud.getTipoEntrega())
                ? "Emark Express"
                : "Agencia Shalom");
        pedido.setFechaEntregaEstimada(calcularEntregaEstimada(solicitud.getTipoEntrega()));

        Set<DetallePedido> detalles = new HashSet<>();

        if (solicitud.getItems() != null) {
            for (SolicitudCompra.ItemCompra itemSolicitud : solicitud.getItems()) {
                DetallePedido detalle = new DetallePedido(
                        itemSolicitud.getProductoId(),
                        itemSolicitud.getCantidad(),
                        itemSolicitud.getPrecioUnitario()
                );
                detalles.add(detalle);

                // Descontar inventario si el producto existe
                if (itemSolicitud.getProductoId() != null) {
                    repositorioProducto.findById(itemSolicitud.getProductoId()).ifPresent(producto -> {
                        int nuevoStock = Math.max(0, producto.getStock() - itemSolicitud.getCantidad());
                        producto.setStock(nuevoStock);
                        repositorioProducto.save(producto);
                    });
                }
            }
        }
        pedido.setDetalles(detalles);

        Pedido pedidoGuardado = repositorioPedido.save(pedido);
        registrarHistorial(pedidoGuardado.getId(), ESTADO_PENDIENTE,
                "Pedido recibido. Pago registrado en modo demostración.");
        metricasSistema.registrarPedidoCreado(pedidoGuardado.getTotal());
        log.info("Pedido creado id={} usuario={} total={} estado={}",
                pedidoGuardado.getId(), enmascararCorreo(correoUsuario),
                pedidoGuardado.getTotal(), pedidoGuardado.getEstado());

        // Simulación de notificación y pasarela de pago
        String notificacion = String.format(
                "[SIMULACIÓN WHATSAPP/EMAIL] ¡Hola %s! Tu pedido #%d por un total de S/ %.2f ha sido procesado exitosamente vía %s. Código de seguimiento: %s. Entrega estimada: %s.",
                pedidoGuardado.getNombreCliente(),
                pedidoGuardado.getId(),
                pedidoGuardado.getTotal(),
                pedidoGuardado.getMetodoPago() == null ? "PAGO" : pedidoGuardado.getMetodoPago().toUpperCase(),
                pedidoGuardado.getCodigoSeguimiento(),
                pedidoGuardado.getFechaEntregaEstimada()
        );

        return new RespuestaConfirmacionPedido(
                pedidoGuardado.getId(),
                pedidoGuardado.getEstado(),
                pedidoGuardado.getTotal(),
                "Compra y procesamiento simulados con éxito",
                notificacion,
                pedidoGuardado.getFechaCreacion(),
                pedidoGuardado.getCodigoSeguimiento(),
                pedidoGuardado.getFechaEntregaEstimada()
        );
    }

    @Override
    public List<Pedido> obtenerPedidosPorUsuario(String correoUsuario) {
        Usuario usuario = repositorioUsuario.findByCorreo(correoUsuario)
                .orElseThrow(() -> new NoSuchElementException("Usuario no encontrado"));
        return cargarHistoriales(repositorioPedido.findByUsuarioIdOrderByFechaCreacionDesc(usuario.getId()));
    }

    @Override
    public List<Pedido> obtenerTodosLosPedidos() {
        return cargarHistoriales(repositorioPedido.findAllByOrderByFechaCreacionDesc());
    }

    @Override
    public Pedido obtenerPedido(Long idPedido, String correoUsuario, boolean esAdministrador) {
        Pedido pedido = buscarPedido(idPedido);
        validarPropietario(pedido, correoUsuario, esAdministrador);
        return cargarHistorial(pedido);
    }

    @Override
    @Transactional
    public Pedido actualizarEstado(Long idPedido, String nuevoEstado, String comentario) {
        Pedido pedido = buscarPedido(idPedido);
        String estado = normalizarEstado(nuevoEstado);

        if (!ESTADOS_VALIDOS.contains(estado)) {
            throw new IllegalArgumentException("Estado no válido: " + nuevoEstado);
        }
        if (ESTADO_CANCELADO.equals(pedido.getEstado())) {
            throw new IllegalStateException("El pedido ya está cancelado y no puede modificarse.");
        }
        if (ESTADO_CANCELADO.equals(estado)) {
            return cancelarInterno(pedido, comentario);
        }
        if (estado.equals(pedido.getEstado())) {
            return cargarHistorial(pedido);
        }

        String estadoAnterior = pedido.getEstado();
        pedido.setEstado(estado);
        if (ESTADO_EN_CAMINO.equals(estado) && esVacio(pedido.getTransportista())) {
            pedido.setTransportista("Emark Express");
        }
        repositorioPedido.save(pedido);
        registrarHistorial(pedido.getId(), estado, comentario);
        log.info("Pedido actualizado id={} estadoAnterior={} estadoNuevo={}",
                pedido.getId(), estadoAnterior, estado);
        return cargarHistorial(pedido);
    }

    @Override
    @Transactional
    public Pedido cancelarPedido(Long idPedido, String motivo, String correoUsuario, boolean esAdministrador) {
        Pedido pedido = buscarPedido(idPedido);
        validarPropietario(pedido, correoUsuario, esAdministrador);

        if (ESTADO_CANCELADO.equals(pedido.getEstado())) {
            throw new IllegalStateException("El pedido ya está cancelado.");
        }
        if (ESTADO_ENTREGADO.equals(pedido.getEstado())) {
            throw new IllegalStateException("Un pedido entregado no puede cancelarse.");
        }
        if (!esAdministrador && !ESTADOS_QUE_PERMITEN_CANCELAR_CLIENTE.contains(pedido.getEstado())) {
            throw new IllegalStateException("Tu pedido ya salió del almacén. Contacta a soporte para gestionar la cancelación.");
        }

        return cancelarInterno(pedido, motivo);
    }

    private Pedido cancelarInterno(Pedido pedido, String motivo) {
        if (ESTADO_CANCELADO.equals(pedido.getEstado())) {
            throw new IllegalStateException("El pedido ya está cancelado.");
        }

        // Devolver el stock de los productos al inventario.
        for (DetallePedido detalle : pedido.getDetalles()) {
            if (detalle.getProductoId() == null || detalle.getCantidad() == null) {
                continue;
            }
            repositorioProducto.findById(detalle.getProductoId()).ifPresent(producto -> {
                producto.setStock(producto.getStock() + detalle.getCantidad());
                repositorioProducto.save(producto);
            });
        }

        pedido.setEstado(ESTADO_CANCELADO);
        repositorioPedido.save(pedido);
        String comentario = esVacio(motivo)
                ? "Pedido cancelado. Se devolvió el stock al inventario."
                : "Pedido cancelado: " + motivo.trim();
        registrarHistorial(pedido.getId(), ESTADO_CANCELADO, comentario);
        metricasSistema.registrarPedidoCancelado();
        log.warn("Pedido cancelado id={} motivo={} total={}",
                pedido.getId(), esVacio(motivo) ? "sin motivo" : motivo.trim(), pedido.getTotal());
        return cargarHistorial(pedido);
    }

    private Pedido buscarPedido(Long idPedido) {
        return repositorioPedido.findById(idPedido)
                .orElseThrow(() -> new NoSuchElementException("Pedido no encontrado"));
    }

    private void validarPropietario(Pedido pedido, String correoUsuario, boolean esAdministrador) {
        if (esAdministrador) {
            return;
        }
        Usuario usuario = repositorioUsuario.findByCorreo(correoUsuario)
                .orElseThrow(() -> new NoSuchElementException("Usuario no encontrado"));
        if (!Objects.equals(pedido.getUsuarioId(), usuario.getId())) {
            throw new NoSuchElementException("Pedido no encontrado");
        }
    }

    private List<Pedido> cargarHistoriales(List<Pedido> pedidos) {
        pedidos.forEach(this::cargarHistorial);
        return pedidos;
    }

    private Pedido cargarHistorial(Pedido pedido) {
        pedido.setHistorial(repositorioHistorial.findByPedidoIdOrderByFechaAscIdAsc(pedido.getId()));
        return pedido;
    }

    private void registrarHistorial(Long pedidoId, String estado, String comentario) {
        repositorioHistorial.save(new HistorialEstadoPedido(
                pedidoId,
                estado,
                esVacio(comentario) ? comentarioPorDefecto(estado) : comentario.trim()
        ));
    }

    private String comentarioPorDefecto(String estado) {
        return switch (estado) {
            case ESTADO_PENDIENTE -> "Pedido recibido. Estamos validando el pago simulado.";
            case ESTADO_CONFIRMADO -> "Pago confirmado. Iniciamos la preparación del pedido.";
            case ESTADO_EN_PREPARACION -> "Tu pedido está siendo preparado y embalado.";
            case ESTADO_EN_CAMINO -> "Tu pedido salió del almacén y está en ruta.";
            case ESTADO_ENTREGADO -> "Pedido entregado. ¡Gracias por tu compra!";
            case ESTADO_CANCELADO -> "Pedido cancelado.";
            default -> "Estado actualizado.";
        };
    }

    private String normalizarEstado(String estado) {
        if (esVacio(estado)) {
            throw new IllegalArgumentException("Debes indicar un estado.");
        }
        return estado.trim().toUpperCase(Locale.ROOT).replace(" ", "_");
    }

    private String generarCodigoSeguimiento() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        return "GM-" + LocalDate.now().getYear() + "-" + sufijo;
    }

    private boolean esEntregaLocal(String tipoEntrega) {
        return tipoEntrega == null || "local".equalsIgnoreCase(tipoEntrega);
    }

    private LocalDateTime calcularEntregaEstimada(String tipoEntrega) {
        int dias = esEntregaLocal(tipoEntrega) ? 1 : 3;
        return LocalDateTime.now().plusDays(dias).withHour(18).withMinute(0).withSecond(0).withNano(0);
    }

    private String enmascararCorreo(String correo) {
        if (esVacio(correo) || !correo.contains("@")) {
            return "anonimo";
        }
        int posicion = correo.indexOf('@');
        String usuario = correo.substring(0, posicion);
        String dominio = correo.substring(posicion);
        if (usuario.length() <= 2) {
            return usuario.charAt(0) + "***" + dominio;
        }
        return usuario.substring(0, 2) + "***" + dominio;
    }

    private boolean esVacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
