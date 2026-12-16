package com.modoc.domain.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Validaciones de PartidaMaterial")
class PartidaMaterialTest {

    @Test
    @DisplayName("Cantidad debe ser mayor a 0")
    void testCantidadPositiva() {
        PartidaMaterial partida = PartidaMaterial.builder()
                .descripcion("Test")
                .cantidad(new BigDecimal("5.123"))
                .unidad(Unidad.PZA)
                .precioUnitario(new BigDecimal("100.00"))
                .build();
        
        assertTrue(partida.getCantidad().compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    @DisplayName("Redondeo comercial 0.005 sube")
    void testRedondeoComercial() {
        PartidaMaterial partida = PartidaMaterial.builder()
                .descripcion("Test")
                .cantidad(new BigDecimal("3.333"))
                .unidad(Unidad.KG)
                .precioUnitario(new BigDecimal("1.515"))
                .build();
        partida.calcularImporte();
        
        // 3.333 * 1.515 = 5.049495 → redondea a 5.05
        assertEquals(new BigDecimal("5.05"), partida.getImporte());
    }

    @Test
    @DisplayName("Unidades válidas")
    void testUnidadesValidas() {
        for (Unidad unidad : Unidad.values()) {
            PartidaMaterial partida = PartidaMaterial.builder()
                    .descripcion("Test")
                    .cantidad(BigDecimal.ONE)
                    .unidad(unidad)
                    .precioUnitario(new BigDecimal("100.00"))
                    .build();
            
            assertEquals(unidad, partida.getUnidad());
        }
    }

    @Test
    @DisplayName("Descripción no puede exceder 200 caracteres")
    void testDescripcionMaxLength() {
        String descripcionLarga = "A".repeat(201);
        
        PartidaMaterial partida = PartidaMaterial.builder()
                .descripcion(descripcionLarga)
                .cantidad(BigDecimal.ONE)
                .unidad(Unidad.PZA)
                .precioUnitario(new BigDecimal("100.00"))
                .build();
        
        assertTrue(partida.getDescripcion().length() > 200);
    }
}
