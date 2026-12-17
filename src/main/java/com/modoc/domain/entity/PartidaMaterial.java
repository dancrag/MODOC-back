package com.modoc.domain.entity;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "partidas_material")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Partida de material de una orden")
public class PartidaMaterial {
    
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
    @NotBlank(message = "Descripción es obligatoria")
    @Size(max = 200, message = "Descripción no puede exceder 200 caracteres")
    @Schema(description = "Descripción del material (máx. 200)", example = "Tornillo hexagonal 1/4\"", maxLength = 200,
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String descripcion;
    
    @Column(nullable = false, precision = 10, scale = 3)
    @NotNull(message = "Cantidad es obligatoria")
    @Positive(message = "Cantidad debe ser mayor a 0")
    @DecimalMax(value = "999999.999", message = "Cantidad excede el máximo permitido")
    @Schema(description = "Cantidad (> 0 y ≤ 999999.999)", example = "10.000", maximum = "999999.999",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal cantidad;
    
    @Enumerated(EnumType.STRING)
    @NotNull(message = "Unidad es obligatoria")
    @Column(nullable = false)
    @Schema(description = "Unidad de medida", example = "PZA", requiredMode = Schema.RequiredMode.REQUIRED)
    private Unidad unidad;
    
    @Column(nullable = false, precision = 12, scale = 2)
    @NotNull(message = "Precio unitario es obligatorio")
    @Positive(message = "Precio unitario debe ser mayor a 0")
    @DecimalMax(value = "999999.99", message = "Precio unitario excede el máximo permitido")
    @Schema(description = "Precio unitario (> 0 y ≤ 999999.99)", example = "12.50", maximum = "999999.99",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal precioUnitario;
    
    @Column(nullable = false, precision = 12, scale = 2)
    @Schema(description = "Importe calculado por el servidor", example = "125.00", accessMode = Schema.AccessMode.READ_ONLY)
    private BigDecimal importe;
    
    @PrePersist
    @PreUpdate
    public void calcularImporte() {
        if (this.cantidad != null && this.precioUnitario != null) {
            // Redondeo comercial: 0.005 sube
            this.importe = this.cantidad
                    .multiply(this.precioUnitario)
                    .setScale(2, java.math.RoundingMode.HALF_UP);
        }
    }
}
