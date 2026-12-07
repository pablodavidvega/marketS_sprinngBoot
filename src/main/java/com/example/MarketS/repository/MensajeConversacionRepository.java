package com.example.MarketS.repository;

import com.example.MarketS.model.MensajeConversacion;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface MensajeConversacionRepository extends JpaRepository<MensajeConversacion, Long> {

    // Más recientes primero: page=0 trae los últimos 30 y las páginas siguientes los anteriores
    // (mismo esquema que el chat de pedidos).
    @Query(value = "SELECT m FROM MensajeConversacion m JOIN FETCH m.autor WHERE m.conversacion.id = :conversacionId ORDER BY m.fechaEnvio DESC",
            countQuery = "SELECT COUNT(m) FROM MensajeConversacion m WHERE m.conversacion.id = :conversacionId")
    Page<MensajeConversacion> findPagina(@Param("conversacionId") Long conversacionId, Pageable pageable);

    @Modifying
    @Query("UPDATE MensajeConversacion m SET m.leido = true " +
            "WHERE m.conversacion.id = :conversacionId AND m.autor.id <> :lectorId AND m.leido = false")
    void marcarLeidos(@Param("conversacionId") Long conversacionId, @Param("lectorId") Long lectorId);

    // [conversacionId, cantidad] de mensajes sin leer escritos por la otra parte.
    @Query("SELECT m.conversacion.id, COUNT(m) FROM MensajeConversacion m " +
            "WHERE m.conversacion.id IN :ids AND m.autor.id <> :lectorId AND m.leido = false " +
            "GROUP BY m.conversacion.id")
    List<Object[]> contarNoLeidosPorConversacion(@Param("ids") Collection<Long> ids, @Param("lectorId") Long lectorId);

    // Último mensaje de cada conversación cuando sigue sin leer y se envió dentro de la ventana
    // [desde, hasta] — para el recordatorio diario de mensajes sin responder.
    @Query("SELECT m FROM MensajeConversacion m JOIN FETCH m.conversacion c JOIN FETCH c.producto " +
            "JOIN FETCH c.comprador JOIN FETCH c.vendedor " +
            "WHERE m.leido = false AND m.fechaEnvio BETWEEN :desde AND :hasta " +
            "AND m.fechaEnvio = (SELECT MAX(m2.fechaEnvio) FROM MensajeConversacion m2 WHERE m2.conversacion.id = c.id)")
    List<MensajeConversacion> findUltimosSinLeer(@Param("desde") java.time.LocalDateTime desde,
                                                 @Param("hasta") java.time.LocalDateTime hasta);

    @Query("SELECT COUNT(m) FROM MensajeConversacion m " +
            "WHERE (m.conversacion.comprador.id = :usuarioId OR m.conversacion.vendedor.id = :usuarioId) " +
            "AND m.autor.id <> :usuarioId AND m.leido = false")
    long contarNoLeidosDelUsuario(@Param("usuarioId") Long usuarioId);
}
