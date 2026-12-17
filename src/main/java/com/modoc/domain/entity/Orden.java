package com.modoc.domain.entity;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "ordenes", indexes = {
        @Index(name = "idx_ordenes_proveedor", columnList = "proveedor"),
        @Index(name = "idx_ordenes_estatus", columnList = "estatus"),
        @Index(name = "idx_ordenes_tipo", columnList = "tipo")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Datos de una orden de compra o servicio para crearla, editarla o corregirla. "
        + "El folio, el estatus y los totales los asigna el servidor.")
public class Orden {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Schema(description = "Identificador de la orden (asignado por el servidor)", example = "1", accessMode = Schema.AccessMode.READ_ONLY)
    private Long id;
    
    @Column(unique = true, nullable = false, length = 20)
    @NotBlank(message = "Folio es obligatorio")
    @Pattern(regexp = "OC-\\d{4}-\\d{4}", message = "Folio debe estar en formato OC-AAAA-NNNN")
    @Schema(description = "Folio OC-AAAA-NNNN generado por el servidor", example = "OC-2025-0001", accessMode = Schema.AccessMode.READ_ONLY)
    private String folio;
    
    @Enumerated(EnumType.STRING)
    @NotNull(message = "Tipo de orden es obligatorio")
    @Column(nullable = false)
    @Schema(description = "Tipo de orden: COMPRA (material), SERVICIO (horas) o MIXTA (ambas)", example = "COMPRA",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private TipoOrden tipo;
    
    @Column(nullable = false, length = 150)
    @NotBlank(message = "Proveedor es obligatorio")
    @Size(max = 150, message = "Proveedor no puede exceder 150 caracteres")
    @Schema(description = "Proveedor (máx. 150 caracteres)", example = "Ferretería del Centro S.A. de C.V.",
            maxLength = 150, requiredMode = Schema.RequiredMode.REQUIRED)
    private String proveedor;
    
    @Column(nullable = false)
    @NotNull(message = "Fecha de solicitud es obligatoria")
    @Schema(description = "Fecha de solicitud (no futura)", example = "2025-01-15", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDate fechaSolicitud;
    
    @Column(nullable = false)
    @NotNull(message = "Fecha requerida es obligatoria")
    @Schema(description = "Fecha requerida (igual o posterior a la de solicitud)", example = "2025-01-30",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDate fechaRequerida;
    
    @Column(length = 500)
    @Size(max = 500, message = "Observaciones no puede exceder 500 caracteres")
    @Schema(description = "Observaciones (máx. 500 caracteres)", example = "Entregar en almacén central", maxLength = 500)
    private String observaciones;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    @Schema(description = "Estatus de la orden (lo gestiona el flujo)", example = "BORRADOR", accessMode = Schema.AccessMode.READ_ONLY)
    private EstatusOrden estatus = EstatusOrden.BORRADOR;
    
    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    @Schema(description = "Suma de importes de las partidas (calculado)", example = "125.00", accessMode = Schema.AccessMode.READ_ONLY)
    private BigDecimal subtotal = BigDecimal.ZERO;
    
    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    @Schema(description = "IVA 16 % del subtotal (calculado)", example = "20.00", accessMode = Schema.AccessMode.READ_ONLY)
    private BigDecimal iva = BigDecimal.ZERO;
    
    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    @Schema(description = "Subtotal + IVA (calculado)", example = "145.00", accessMode = Schema.AccessMode.READ_ONLY)
    private BigDecimal total = BigDecimal.ZERO;
    
    @Column(length = 500)
    @Schema(description = "Motivo del último rechazo (se asigna en /rechazar)", accessMode = Schema.AccessMode.READ_ONLY)
    private String motivoRechazo;
    
    // S26: datos de aprobación. Columnas opcionales (ddl-auto=update las agrega sin backfill):
    // las órdenes aprobadas antes de este cambio quedan en null ("sin registro" en el PDF)
    @Column(name = "fecha_aprobacion")
    @Schema(description = "Instante de la aprobación (lo asigna /aprobar)", accessMode = Schema.AccessMode.READ_ONLY)
    private Instant fechaAprobacion;
    
    @Column(name = "usuario_aprobacion", length = 100)
    @Schema(description = "Usuario que aprobó la orden (lo asigna /aprobar)", accessMode = Schema.AccessMode.READ_ONLY)
    private String usuarioAprobacion;
    
    // BatchSize: al listar una página, las partidas de todas sus órdenes se cargan en una sola
    // consulta por colección (sin N+1 y sin fetch join, que forzaría el paginado en memoria)
    @OneToMany(mappedBy = "orden", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @BatchSize(size = 100)
    @Builder.Default
    @Schema(description = "Partidas de material (órdenes COMPRA o MIXTA)")
    private List<PartidaMaterial> partidasMaterial = new ArrayList<>();
    
    @OneToMany(mappedBy = "orden", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @BatchSize(size = 100)
    @Builder.Default
    @Schema(description = "Partidas de horas de servicio (órdenes SERVICIO o MIXTA)")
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
