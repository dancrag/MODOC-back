package com.modoc.domain.entity;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;


@Entity
@Table(name = "bitacora")
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class Bitacora {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String orden;

    @Column(nullable = false)
    private String usuario;

    @Column(nullable = false)
    private String email;

    @Column(name = "fecha_actividad")
    @Builder.Default
    private Instant fechaActividad = Instant.now();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Schema(description = "Estatus de la orden (lo gestiona el flujo)", example = "BORRADOR", accessMode = Schema.AccessMode.READ_ONLY)
    private EstatusOrden estado;

    @Column(nullable = false)
    private String actividad;

}
