package com.example.emarkGM.modelo.repositorio;

import com.example.emarkGM.modelo.entidad.HistorialEstadoPedido;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RepositorioHistorialPedido extends CrudRepository<HistorialEstadoPedido, Long> {
    List<HistorialEstadoPedido> findByPedidoIdOrderByFechaAscIdAsc(Long pedidoId);
}
