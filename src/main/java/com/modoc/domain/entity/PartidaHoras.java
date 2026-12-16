package com.modoc.domain.entity;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "partidas_horas")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Partida de horas de servicio de una orden")
public class PartidaHoras {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Schema(description = "Identificador de la partida (asignado por el servidor)", example = "1", accessMode = Schema.AccessMode.READ_ONLY)
    private Long id;
    
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "orden_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @Schema(hidden = true)
    private Orden orden;
    
    @Column(nullable = false, length = 200)
    @NotBlank(message = "Actividad es obligatoria")
    @Size(max = 200, message = "Actividad no puede exceder 200 caracteres")
    @Schema(description = "Actividad realizada (máx. 200)", example = "Instalación de cableado", maxLength = 200,
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String actividad;
    
    @Column(nullable = false, length = 100)
    @NotBlank(message = "Persona es obligatoria")
    @Schema(description = "Persona que realiza la actividad (máx. 100)", example = "Juan Pérez", maxLength = 100,
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String persona;
    
    @Column(nullable = false, precision = 8, scale = 2)
    @NotNull(message = "Horas es obligatorio")
    @Positive(message = "Horas debe ser mayor a 0")
    @DecimalMax(value = "160.00", message = "Horas no puede exceder 160")
    @Schema(description = "Horas trabajadas (> 0 y ≤ 160)", example = "8.00", maximum = "160",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal horas;
    
    @Column(nullable = false, precision = 12, scale = 2)
    @NotNull(message = "Tarifa hora es obligatoria")
    @Positive(message = "Tarifa hora debe ser mayor a 0")
    @DecimalMax(value = "999999.99", message = "Tarifa hora excede el máximo permitido")
    @Schema(description = "Tarifa por hora (> 0 y ≤ 999999.99)", example = "350.00", maximum = "999999.99",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal tarifaHora;
    
    @Column(nullable = false, precision = 12, scale = 2)
    @Schema(description = "Importe calculado por el servidor", example = "2800.00", accessMode = Schema.AccessMode.READ_ONLY)
    private BigDecimal importe;
    
    @PrePersist
    @PreUpdate
    public void calcularImporte() {
        if (this.horas != null && this.tarifaHora != null) {
            // Redondeo comercial: 0.005 sube
            this.importe = this.horas
                    .multiply(this.tarifaHora)
                    .setScale(2, java.math.RoundingMode.HALF_UP);
        }
    }
}
