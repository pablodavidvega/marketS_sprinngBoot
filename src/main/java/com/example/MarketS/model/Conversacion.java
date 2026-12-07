package com.example.MarketS.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

// Conversación entre un comprador interesado y el vendedor de un producto (modelo tipo
// Marketplace, ver MS2version.md). Hay una sola por (producto, comprador): si el comprador
// vuelve a escribir desde el mismo producto, se reutiliza.
//
// ultimoMensaje/fechaUltimoMensaje se guardan desnormalizados para poder listar la bandeja de
// mensajes ordenada y con vista previa sin consultar los mensajes de cada conversación.
@Entity
@Table(name = "conversacion",
       uniqueConstraints = @UniqueConstraint(columnNames = {"producto_id", "comprador_id"}),
       indexes = {
               @Index(name = "idx_conversacion_comprador", columnList = "comprador_id, fecha_ultimo_mensaje"),
               @Index(name = "idx_conversacion_vendedor", columnList = "vendedor_id, fecha_ultimo_mensaje")
       })
@Getter
@Setter
@NoArgsConstructor
public class Conversacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "comprador_id", nullable = false)
    private User comprador;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendedor_id", nullable = false)
    private User vendedor;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "fecha_ultimo_mensaje", nullable = false)
    private LocalDateTime fechaUltimoMensaje;

    @Column(name = "ultimo_mensaje", length = 200)
    private String ultimoMensaje;
}
