package com.modoc.domain.entity;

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
public class PartidaHoras {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "orden_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Orden orden;
    
    @Column(nullable = false, length = 200)
    @NotBlank(message = "Actividad es obligatoria")
    @Size(max = 200, message = "Actividad no puede exceder 200 caracteres")
    private String actividad;
    
    @Column(nullable = false, length = 100)
    @NotBlank(message = "Persona es obligatoria")
    private String persona;
    
    @Column(nullable = false, precision = 8, scale = 2)
    @NotNull(message = "Horas es obligatorio")
    @Positive(message = "Horas debe ser mayor a 0")
    @DecimalMax(value = "160.00", message = "Horas no puede exceder 160")
    private BigDecimal horas;
    
    @Column(nullable = false, precision = 12, scale = 2)
    @NotNull(message = "Tarifa hora es obligatoria")
    @Positive(message = "Tarifa hora debe ser mayor a 0")
    @DecimalMax(value = "999999.99", message = "Tarifa hora excede el máximo permitido")
    private BigDecimal tarifaHora;
    
    @Column(nullable = false, precision = 12, scale = 2)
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
