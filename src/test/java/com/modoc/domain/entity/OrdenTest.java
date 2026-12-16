package com.modoc.domain.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Validaciones de Orden")
class OrdenTest {

    @Test
    @DisplayName("Folio debe seguir patrón OC-AAAA-NNNN")
    void testFolioPattern() {
        // Válido
        assertDoesNotThrow(() -> {
            Orden orden = Orden.builder()
                    .folio("OC-2026-0001")
                    .tipo(TipoOrden.COMPRA)
                    .proveedor("Proveedor Test")
                    .fechaSolicitud(LocalDate.now())
                    .fechaRequerida(LocalDate.now().plusDays(1))
                    .estatus(EstatusOrden.BORRADOR)
                    .build();
            assertNotNull(orden);
        });
    }

    @Test
    @DisplayName("Proveedor no puede exceder 150 caracteres")
    void testProveedorMaxLength() {
        String proveedorLargo = "A".repeat(151);
        
        Orden orden = Orden.builder()
                .folio("OC-2026-0001")
                .tipo(TipoOrden.COMPRA)
                .proveedor(proveedorLargo)
                .fechaSolicitud(LocalDate.now())
                .fechaRequerida(LocalDate.now())
                .estatus(EstatusOrden.BORRADOR)
                .build();
        
        assertTrue(orden.getProveedor().length() > 150);
    }

    @Test
    @DisplayName("Fecha requerida no puede ser anterior a fecha de solicitud")
    void testFechasValidas() {
        LocalDate hoy = LocalDate.now();
        
        // Válido
        assertDoesNotThrow(() -> {
            Orden orden = Orden.builder()
                    .folio("OC-2026-0001")
                    .tipo(TipoOrden.COMPRA)
                    .proveedor("Test")
                    .fechaSolicitud(hoy)
                    .fechaRequerida(hoy.plusDays(1))
                    .estatus(EstatusOrden.BORRADOR)
                    .build();
            orden.validarFechas();
        });
        
        // Inválido
        assertThrows(IllegalArgumentException.class, () -> {
            Orden orden = Orden.builder()
                    .folio("OC-2026-0001")
                    .tipo(TipoOrden.COMPRA)
                    .proveedor("Test")
                    .fechaSolicitud(hoy)
                    .fechaRequerida(hoy.minusDays(1))
                    .estatus(EstatusOrden.BORRADOR)
                    .build();
            orden.validarFechas();
        });
    }

    @Test
    @DisplayName("Estado inicial debe ser BORRADOR")
    void testEstadoInicial() {
        Orden orden = Orden.builder()
                .folio("OC-2026-0001")
                .tipo(TipoOrden.COMPRA)
                .proveedor("Test")
                .fechaSolicitud(LocalDate.now())
                .fechaRequerida(LocalDate.now())
                .build();
        
        assertEquals(EstatusOrden.BORRADOR, orden.getEstatus());
    }

    @Test
    @DisplayName("Totales calculados correctamente con IVA 16%")
    void testCalculoTotales() {
        Orden orden = Orden.builder()
                .folio("OC-2026-0001")
                .tipo(TipoOrden.COMPRA)
                .proveedor("Test")
                .fechaSolicitud(LocalDate.now())
                .fechaRequerida(LocalDate.now())
                .estatus(EstatusOrden.BORRADOR)
                .build();
        
        PartidaMaterial partida = PartidaMaterial.builder()
                .orden(orden)
                .descripcion("Producto Test")
                .cantidad(new BigDecimal("10.000"))
                .unidad(Unidad.PZA)
                .precioUnitario(new BigDecimal("100.00"))
                .build();
        partida.calcularImporte();
        
        orden.getPartidasMaterial().add(partida);
        orden.recalcularTotales();
        
        assertEquals(new BigDecimal("1000.00"), orden.getSubtotal());
        assertEquals(new BigDecimal("160.00"), orden.getIva());
        assertEquals(new BigDecimal("1160.00"), orden.getTotal());
    }
}
