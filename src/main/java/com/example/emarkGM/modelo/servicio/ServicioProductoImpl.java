package com.example.emarkGM.modelo.servicio;

import com.example.emarkGM.modelo.solicitud.SolicitudProducto;
import com.example.emarkGM.modelo.entidad.Producto;
import com.example.emarkGM.modelo.repositorio.RepositorioProducto;
import com.example.emarkGM.mantenimiento.ServicioMantenimiento;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class ServicioProductoImpl implements ServicioProducto {

    private static final Logger log = LoggerFactory.getLogger(ServicioProductoImpl.class);

    private final RepositorioProducto repositorioProducto;
    private final ServicioMantenimiento servicioMantenimiento;

    public ServicioProductoImpl(RepositorioProducto repositorioProducto,
                                ServicioMantenimiento servicioMantenimiento) {
        this.repositorioProducto = repositorioProducto;
        this.servicioMantenimiento = servicioMantenimiento;
    }

    @Override
    public List<Producto> obtenerTodos() {
        List<Producto> productos = new ArrayList<>();
        repositorioProducto.findAll().forEach(productos::add);
        return productos;
    }

    @Override
    public Optional<Producto> obtenerPorId(Long id) {
        return repositorioProducto.findById(id);
    }

    @Override
    public List<Producto> obtenerPorCategoriaId(Long categoriaId) {
        return repositorioProducto.findByCategoriaId(categoriaId);
    }

    @Override
    public List<Producto> buscar(String termino) {
        if (termino == null || termino.isBlank()) {
            return obtenerTodos();
        }
        return repositorioProducto.buscarProductos(termino);
    }

    @Override
    public Producto crear(SolicitudProducto solicitud) {
        Producto producto = new Producto(
                null,
                solicitud.getNombre(),
                solicitud.getPrecio(),
                solicitud.getStock(),
                solicitud.getCategoriaId(),
                solicitud.getMarca(),
                solicitud.getMaquinaria(),
                solicitud.getUrlImagen(),
                solicitud.getDescripcion(),
                solicitud.getEspecificaciones()
        );
        Producto productoGuardado = repositorioProducto.save(producto);
        log.info("Producto creado id={} nombre={} stock={}",
                productoGuardado.getId(), productoGuardado.getNombre(), productoGuardado.getStock());
        actualizarIndicadoresInventario();
        return productoGuardado;
    }

    @Override
    public Producto actualizar(Long id, SolicitudProducto solicitud) {
        Producto existente = repositorioProducto.findById(id)
                .orElseThrow(() -> new RuntimeException("Producto no encontrado con id: " + id));

        existente.setNombre(solicitud.getNombre());
        existente.setPrecio(solicitud.getPrecio());
        existente.setStock(solicitud.getStock());
        existente.setCategoriaId(solicitud.getCategoriaId());
        existente.setMarca(solicitud.getMarca());
        existente.setMaquinaria(solicitud.getMaquinaria());
        existente.setUrlImagen(solicitud.getUrlImagen());
        existente.setDescripcion(solicitud.getDescripcion());
        existente.setEspecificaciones(solicitud.getEspecificaciones());

        Producto productoGuardado = repositorioProducto.save(existente);
        log.info("Producto actualizado id={} nombre={} stock={}",
                productoGuardado.getId(), productoGuardado.getNombre(), productoGuardado.getStock());
        actualizarIndicadoresInventario();
        return productoGuardado;
    }

    @Override
    public void eliminar(Long id) {
        repositorioProducto.deleteById(id);
        log.warn("Producto eliminado id={}", id);
        actualizarIndicadoresInventario();
    }

    private void actualizarIndicadoresInventario() {
        try {
            servicioMantenimiento.verificarStockBajo();
        } catch (Exception excepcion) {
            log.warn("No se pudieron actualizar los indicadores de inventario: {}", excepcion.getMessage());
        }
    }
}
