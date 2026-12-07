package com.example.MarketS.repository;

import com.example.MarketS.model.ResenaComprador;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ResenaCompradorRepository extends JpaRepository<ResenaComprador, Long> {

    boolean existsByVentaId(Long ventaId);

    long countByCompradorId(Long compradorId);

    // Usado al validar si un usuario se puede borrar (ver UserServiceImpl.eliminarUsuario):
    // calificaciones que otros vendedores le dejaron a este usuario como comprador.
    boolean existsByVendedorId(Long vendedorId);

    @Query("SELECT COALESCE(AVG(r.calificacion), 0.0) FROM ResenaComprador r WHERE r.comprador.id = :compradorId")
    Double avgCalificacionByCompradorId(@Param("compradorId") Long compradorId);

    // Batch: [compradorId, promedio, total] para TODOS los compradores con al menos una
    // calificación — 1 sola query en vez de una por comprador.
    @Query("SELECT r.comprador.id, AVG(r.calificacion), COUNT(r) FROM ResenaComprador r GROUP BY r.comprador.id")
    List<Object[]> findEstadisticasAgrupadasPorComprador();

    // Ventas (de la lista dada) que ya tienen calificación del comprador.
    @Query("SELECT r.venta.id FROM ResenaComprador r WHERE r.venta.id IN :ventaIds")
    List<Long> findVentaIdsCalificadas(@Param("ventaIds") List<Long> ventaIds);
}
