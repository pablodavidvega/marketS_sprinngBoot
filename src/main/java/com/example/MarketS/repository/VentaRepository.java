package com.example.MarketS.repository;

import com.example.MarketS.model.Venta;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface VentaRepository extends JpaRepository<Venta, Long> {

    @Query("SELECT v FROM Venta v WHERE v.conversacion.id = :conversacionId ORDER BY v.fecha DESC")
    List<Venta> findByConversacion(@Param("conversacionId") Long conversacionId);

    // ── Vendedor ────────────────────────────────────────────────────────────

    @Query("SELECT COALESCE(SUM(v.precioUnitario * v.cantidad), 0) FROM Venta v WHERE v.vendedor.id = :vendedorId")
    Double sumIngresosByVendedor(@Param("vendedorId") Long vendedorId);

    long countByVendedorId(Long vendedorId);

    @Query("SELECT COALESCE(SUM(v.cantidad), 0) FROM Venta v WHERE v.vendedor.id = :vendedorId")
    long sumUnidadesByVendedor(@Param("vendedorId") Long vendedorId);

    @Query("SELECT COUNT(v) FROM Venta v WHERE v.vendedor.id = :vendedorId AND v.fecha >= :desde")
    long countByVendedorDesde(@Param("vendedorId") Long vendedorId, @Param("desde") LocalDateTime desde);

    // Reporte vendedor: [nombre, unidades, ingresos] por producto desde una fecha.
    @Query("SELECT v.producto.nombre, COALESCE(SUM(v.cantidad), 0), COALESCE(SUM(v.precioUnitario * v.cantidad), 0) " +
            "FROM Venta v WHERE v.vendedor.id = :vendedorId AND v.fecha >= :desde " +
            "GROUP BY v.producto.id, v.producto.nombre " +
            "ORDER BY COALESCE(SUM(v.precioUnitario * v.cantidad), 0) DESC")
    List<Object[]> findVentasPorProducto(@Param("vendedorId") Long vendedorId, @Param("desde") LocalDateTime desde);

    // Reporte vendedor: [año, mes, ingresos, unidades] desde una fecha.
    @Query("SELECT EXTRACT(YEAR FROM v.fecha), EXTRACT(MONTH FROM v.fecha), " +
            "COALESCE(SUM(v.precioUnitario * v.cantidad), 0), COALESCE(SUM(v.cantidad), 0) " +
            "FROM Venta v WHERE v.vendedor.id = :vendedorId AND v.fecha >= :desde " +
            "GROUP BY EXTRACT(YEAR FROM v.fecha), EXTRACT(MONTH FROM v.fecha) " +
            "ORDER BY EXTRACT(YEAR FROM v.fecha), EXTRACT(MONTH FROM v.fecha)")
    List<Object[]> findVentasPorMes(@Param("vendedorId") Long vendedorId, @Param("desde") LocalDateTime desde);

    // [vendedorId, cantidad de ventas] para todos los vendedores (reputación en batch).
    @Query("SELECT v.vendedor.id, COUNT(v) FROM Venta v GROUP BY v.vendedor.id")
    List<Object[]> countAgrupadoPorVendedor();

    // ── Comprador ───────────────────────────────────────────────────────────

    long countByCompradorId(Long compradorId);

    @Query("SELECT COALESCE(SUM(v.precioUnitario * v.cantidad), 0) FROM Venta v WHERE v.comprador.id = :compradorId")
    Double sumGastoByComprador(@Param("compradorId") Long compradorId);

    @Query(value = "SELECT v FROM Venta v JOIN FETCH v.producto JOIN FETCH v.vendedor WHERE v.comprador.id = :compradorId ORDER BY v.fecha DESC",
            countQuery = "SELECT COUNT(v) FROM Venta v WHERE v.comprador.id = :compradorId")
    Page<Venta> findComprasDe(@Param("compradorId") Long compradorId, Pageable pageable);

    @Query("SELECT v.comprador.id, COUNT(v) FROM Venta v GROUP BY v.comprador.id")
    List<Object[]> countAgrupadoPorComprador();

    @Query("SELECT COUNT(v) > 0 FROM Venta v WHERE v.producto.id = :productoId AND v.comprador.id = :compradorId")
    boolean haCompradoProducto(@Param("productoId") Long productoId, @Param("compradorId") Long compradorId);

    // ── Producto ────────────────────────────────────────────────────────────

    @Query("SELECT COALESCE(SUM(v.cantidad), 0) FROM Venta v WHERE v.producto.id = :productoId")
    Long sumCantidadVendidaByProductoId(@Param("productoId") Long productoId);

    // [productoId, totalVendido] para una lista de productos — 1 sola query.
    @Query("SELECT v.producto.id, COALESCE(SUM(v.cantidad), 0) FROM Venta v WHERE v.producto.id IN :ids GROUP BY v.producto.id")
    List<Object[]> findTotalVendidoByProductoIds(@Param("ids") List<Long> ids);

    // ── Comunidad (admin) ───────────────────────────────────────────────────

    @Query("SELECT COUNT(DISTINCT v.comprador.id) FROM Venta v")
    long countCompradoresDistintos();

    @Query("SELECT COALESCE(SUM(v.precioUnitario * v.cantidad), 0) FROM Venta v")
    double sumTotal();

    // [fecha, total] de cada venta desde una fecha (se agrupa por semana en memoria).
    @Query("SELECT v.fecha, v.precioUnitario * v.cantidad FROM Venta v WHERE v.fecha >= :desde")
    List<Object[]> findFechaYTotalDesde(@Param("desde") LocalDateTime desde);

    boolean existsByCompradorId(Long compradorId);

    boolean existsByVendedorId(Long vendedorId);
}
