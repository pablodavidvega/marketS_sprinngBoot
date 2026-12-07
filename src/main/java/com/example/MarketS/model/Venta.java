package com.example.MarketS.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

// Venta concretada entre comprador y vendedor (modelo tipo Marketplace, ver MS2version.md).
// La registra el vendedor desde una conversación ("Marcar como vendido a @comprador") una vez
// que acordaron pago y entrega por fuera de la app. MarketS no procesa el pago: esto es solo
// el registro que alimenta el stock, las reseñas, la reputación y los reportes.
@Entity
@Table(name = "venta", indexes = {
        @Index(name = "idx_venta_vendedor_fecha", columnList = "vendedor_id, fecha"),
        @Index(name = "idx_venta_comprador", columnList = "comprador_id"),
        @Index(name = "idx_venta_producto", columnList = "producto_id")
})
@Getter
@Setter
@NoArgsConstructor
public class Venta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversacion_id", nullable = false)
    private Conversacion conversacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "comprador_id", nullable = false)
    private User comprador;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendedor_id", nullable = false)
    private User vendedor;

    @Column(nullable = false)
    private Integer cantidad;

    // Precio del producto al momento de la venta (el vendedor puede cambiarlo después).
    @Column(name = "precio_unitario", nullable = false)
    private Double precioUnitario;

    @Column(nullable = false)
    private LocalDateTime fecha;

    public double getTotal() {
        return precioUnitario * cantidad;
    }
}
