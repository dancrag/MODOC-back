package com.modoc.domain.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Registro de auditoría de una operación sobre una orden.
 * ordenId se guarda como valor (sin relación JPA) para que el registro sobreviva al borrado de la orden.
 */
@Entity
@Table(name = "bitacora", indexes = {
        @Index(name = "idx_bitacora_folio", columnList = "folio"),
        @Index(name = "idx_bitacora_fecha", columnList = "fecha_actividad")
})
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class Bitacora {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "orden_id", nullable = false)
    private Long ordenId;

    @Column(nullable = false, length = 20)
    private String folio;

    @Column(nullable = false)
    private String usuario;

    @Column(nullable = false)
    private String email;

    @Column(name = "fecha_actividad", nullable = false)
    @Builder.Default
    private Instant fechaActividad = Instant.now();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoOperacion operacion;

    /** Estado antes de la operación; null en CREACION. */
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_anterior", length = 20)
    private EstatusOrden estadoAnterior;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_nuevo", nullable = false, length = 20)
    private EstatusOrden estadoNuevo;

    /** Información adicional opcional (ej: motivo de rechazo). */
    @Column(length = 500)
    private String detalle;
}
