package com.modoc.domain.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "ordenes")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Orden {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(unique = true, nullable = false, length = 20)
    @NotBlank(message = "Folio es obligatorio")
    @Pattern(regexp = "OC-\\d{4}-\\d{4}", message = "Folio debe estar en formato OC-AAAA-NNNN")
    private String folio;
    
    @Enumerated(EnumType.STRING)
    @NotNull(message = "Tipo de orden es obligatorio")
    @Column(nullable = false)
    private TipoOrden tipo;
    
    @Column(nullable = false, length = 150)
    @NotBlank(message = "Proveedor es obligatorio")
    @Size(max = 150, message = "Proveedor no puede exceder 150 caracteres")
    private String proveedor;
    
    @Column(nullable = false)
    @NotNull(message = "Fecha de solicitud es obligatoria")
    private LocalDate fechaSolicitud;
    
    @Column(nullable = false)
    @NotNull(message = "Fecha requerida es obligatoria")
    private LocalDate fechaRequerida;
    
    @Column(length = 500)
    @Size(max = 500, message = "Observaciones no puede exceder 500 caracteres")
    private String observaciones;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private EstatusOrden estatus = EstatusOrden.BORRADOR;
    
    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal subtotal = BigDecimal.ZERO;
    
    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal iva = BigDecimal.ZERO;
    
    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal total = BigDecimal.ZERO;
    
    @Column(length = 500)
    private String motivoRechazo;
    
    @OneToMany(mappedBy = "orden", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Builder.Default
    private List<PartidaMaterial> partidasMaterial = new ArrayList<>();
    
    @OneToMany(mappedBy = "orden", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Builder.Default
    private List<PartidaHoras> partidasHoras = new ArrayList<>();
    
    @PrePersist
    @PreUpdate
    public void validarFechas() {
        // Validar que fecha de solicitud no sea futura (tolerancia de 1 día por zonas horarias)
        if (this.fechaSolicitud != null) {
            LocalDate hoy = LocalDate.now();
            if (this.fechaSolicitud.isAfter(hoy.plusDays(1))) {
                throw new IllegalArgumentException("Fecha de solicitud no puede ser futura");
            }
        }
        
        // Validar que fecha requerida sea >= fecha de solicitud
        if (this.fechaSolicitud != null && this.fechaRequerida != null) {
            if (this.fechaRequerida.isBefore(this.fechaSolicitud)) {
                throw new IllegalArgumentException("Fecha requerida no puede ser anterior a fecha de solicitud");
            }
        }
    }
    
    @PostLoad
    @PostPersist
    @PostUpdate
    public void recalcularTotales() {
        // Inicializar si son null
        if (this.subtotal == null) this.subtotal = BigDecimal.ZERO;
        if (this.iva == null) this.iva = BigDecimal.ZERO;
        if (this.total == null) this.total = BigDecimal.ZERO;
        
        this.subtotal = BigDecimal.ZERO;
        
        if (this.partidasMaterial != null) {
            for (PartidaMaterial partida : this.partidasMaterial) {
                BigDecimal importe = partida.getImporte();
                if (importe != null) {
                    this.subtotal = this.subtotal.add(importe);
                }
            }
        }
        
        if (this.partidasHoras != null) {
            for (PartidaHoras partida : this.partidasHoras) {
                BigDecimal importe = partida.getImporte();
                if (importe != null) {
                    this.subtotal = this.subtotal.add(importe);
                }
            }
        }
        
        // IVA = 16% del subtotal
        this.iva = this.subtotal.multiply(new BigDecimal("0.16")).setScale(2, java.math.RoundingMode.HALF_UP);
        this.total = this.subtotal.add(this.iva);
    }
}
