package com.example.MarketS.repository;

import com.example.MarketS.model.Conversacion;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ConversacionRepository extends JpaRepository<Conversacion, Long> {

    @Query("SELECT c FROM Conversacion c JOIN FETCH c.producto JOIN FETCH c.comprador JOIN FETCH c.vendedor " +
            "WHERE c.producto.id = :productoId AND c.comprador.id = :compradorId")
    Optional<Conversacion> findByProductoAndComprador(@Param("productoId") Long productoId,
                                                     @Param("compradorId") Long compradorId);

    @Query("SELECT c FROM Conversacion c JOIN FETCH c.producto JOIN FETCH c.comprador JOIN FETCH c.vendedor " +
            "WHERE c.id = :id")
    Optional<Conversacion> findByIdCompleta(@Param("id") Long id);

    long countByFechaCreacionBefore(java.time.LocalDateTime antes);

    // Conversaciones iniciadas antes de una fecha que no terminaron en venta (embudo del admin).
    @Query("SELECT COUNT(c) FROM Conversacion c WHERE c.fechaCreacion < :antes " +
            "AND NOT EXISTS (SELECT v.id FROM Venta v WHERE v.conversacion.id = c.id)")
    long countSinVentaAntesDe(@Param("antes") java.time.LocalDateTime antes);

    // Bandeja de mensajes: conversaciones donde el usuario participa (como comprador o como
    // vendedor), la más reciente primero.
    @Query(value = "SELECT c FROM Conversacion c JOIN FETCH c.producto JOIN FETCH c.comprador JOIN FETCH c.vendedor " +
            "WHERE c.comprador.id = :usuarioId OR c.vendedor.id = :usuarioId ORDER BY c.fechaUltimoMensaje DESC",
            countQuery = "SELECT COUNT(c) FROM Conversacion c WHERE c.comprador.id = :usuarioId OR c.vendedor.id = :usuarioId")
    Page<Conversacion> findDelUsuario(@Param("usuarioId") Long usuarioId, Pageable pageable);
}
