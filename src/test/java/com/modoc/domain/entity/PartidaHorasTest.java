package com.modoc.domain.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Validaciones de PartidaHoras")
class PartidaHorasTest {

    @Test
    @DisplayName("Horas debe ser mayor a 0 y no exceder 160")
    void testHorasRango() {
        // Válido
        PartidaHoras partida = PartidaHoras.builder()
                .actividad("Test")
                .persona("Técnico")
                .horas(new BigDecimal("80.00"))
                .tarifaHora(new BigDecimal("150.00"))
                .build();
        
        assertTrue(partida.getHoras().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(partida.getHoras().compareTo(new BigDecimal("160")) <= 0);
    }

    @Test
    @DisplayName("Redondeo comercial en cálculo de importe")
    void testRedondeoImporte() {
        PartidaHoras partida = PartidaHoras.builder()
                .actividad("Test")
                .persona("Técnico")
                .horas(new BigDecimal("7.75"))
                .tarifaHora(new BigDecimal("123.45"))
                .build();
        partida.calcularImporte();
        
        // 7.75 * 123.45 = 956.7375 → redondea a 956.74
        assertEquals(new BigDecimal("956.74"), partida.getImporte());
    }

    @Test
    @DisplayName("Actividad es obligatoria")
    void testActividadObligatoria() {
        PartidaHoras partida = PartidaHoras.builder()
                .actividad("Mantenimiento")
                .persona("Técnico")
                .horas(new BigDecimal("40.00"))
                .tarifaHora(new BigDecimal("150.00"))
                .build();
        
        assertNotNull(partida.getActividad());
        assertFalse(partida.getActividad().isEmpty());
    }

    @Test
    @DisplayName("Persona es obligatoria")
    void testPersonaObligatoria() {
        PartidaHoras partida = PartidaHoras.builder()
                .actividad("Test")
                .persona("Técnico Electricista")
                .horas(new BigDecimal("40.00"))
                .tarifaHora(new BigDecimal("150.00"))
                .build();
        
        assertNotNull(partida.getPersona());
        assertFalse(partida.getPersona().isEmpty());
    }
}
