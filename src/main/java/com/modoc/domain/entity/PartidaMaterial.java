package com.modoc.domain.entity;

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
public class PartidaMaterial {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "orden_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Orden orden;
    
    @Column(nullable = false, length = 200)
    @NotBlank(message = "Descripción es obligatoria")
    @Size(max = 200, message = "Descripción no puede exceder 200 caracteres")
    private String descripcion;
    
    @Column(nullable = false, precision = 10, scale = 3)
    @NotNull(message = "Cantidad es obligatoria")
    @Positive(message = "Cantidad debe ser mayor a 0")
    @DecimalMax(value = "999999.999", message = "Cantidad excede el máximo permitido")
    private BigDecimal cantidad;
    
    @Enumerated(EnumType.STRING)
    @NotNull(message = "Unidad es obligatoria")
    @Column(nullable = false)
    private Unidad unidad;
    
    @Column(nullable = false, precision = 12, scale = 2)
    @NotNull(message = "Precio unitario es obligatorio")
    @Positive(message = "Precio unitario debe ser mayor a 0")
    @DecimalMax(value = "999999.99", message = "Precio unitario excede el máximo permitido")
    private BigDecimal precioUnitario;
    
    @Column(nullable = false, precision = 12, scale = 2)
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
