package com.modoc.domain.service;

import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.EstatusOrden;
import com.modoc.domain.entity.TipoOrden;
import com.modoc.domain.entity.PartidaMaterial;
import com.modoc.domain.entity.Unidad;
import com.modoc.domain.repository.OrdenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("Tests del Servicio de Órdenes")
class OrdenServiceTest {

    @Mock
    private OrdenRepository ordenRepository;

    @Mock
    private BitacoraService bitacoraService;

    @InjectMocks
    private OrdenService ordenService;

    private Orden orden;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        orden = Orden.builder()
                .id(1L)
                .folio("OC-2026-0001")
                .tipo(TipoOrden.COMPRA)
                .proveedor("Proveedor Test")
                .fechaSolicitud(LocalDate.now())
                .fechaRequerida(LocalDate.now().plusDays(1))
                .estatus(EstatusOrden.BORRADOR)
                .build();
    }

    @Test
    @DisplayName("Crear orden inicia en BORRADOR")
    void testCreateOrdenBorrador() {
        when(ordenRepository.save(any(Orden.class))).thenReturn(orden);

        Orden resultado = ordenService.createOrden(orden);

        assertEquals(EstatusOrden.BORRADOR, resultado.getEstatus());
        verify(ordenRepository).save(orden);
    }

    @Test
    @DisplayName("Enviar orden: BORRADOR → ENVIADA (con al menos una partida)")
    void testEnviarOrden() {
        PartidaMaterial partida = PartidaMaterial.builder()
                .descripcion("Test")
                .cantidad(new BigDecimal("1"))
                .unidad(Unidad.PZA)
                .precioUnitario(new BigDecimal("100.00"))
                .build();
        orden.getPartidasMaterial().add(partida);
        orden.setEstatus(EstatusOrden.BORRADOR);

        when(ordenRepository.findById(1L)).thenReturn(Optional.of(orden));
        when(ordenRepository.save(any(Orden.class))).thenAnswer(invocation -> {
            Orden o = invocation.getArgument(0);
            o.setEstatus(EstatusOrden.ENVIADA);
            return o;
        });

        Orden resultado = ordenService.enviarOrden(1L);

        assertEquals(EstatusOrden.ENVIADA, resultado.getEstatus());
        verify(ordenRepository).findById(1L);
        verify(ordenRepository).save(any(Orden.class));
    }

    @Test
    @DisplayName("No se puede enviar orden sin partidas")
    void testEnviarOrdenSinPartidas() {
        when(ordenRepository.findById(1L)).thenReturn(Optional.of(orden));

        assertThrows(IllegalStateException.class, () -> ordenService.enviarOrden(1L));
        verify(ordenRepository, never()).save(any());
    }

    @Test
    @DisplayName("Aprobar orden: ENVIADA → APROBADA")
    void testAprobarOrden() {
        orden.setEstatus(EstatusOrden.ENVIADA);

        when(ordenRepository.findById(1L)).thenReturn(Optional.of(orden));
        when(ordenRepository.save(any(Orden.class))).thenAnswer(invocation -> {
            Orden o = invocation.getArgument(0);
            o.setEstatus(EstatusOrden.APROBADA);
            return o;
        });

        Orden resultado = ordenService.aprobarOrden(1L);

        assertEquals(EstatusOrden.APROBADA, resultado.getEstatus());
        verify(ordenRepository).save(any(Orden.class));
    }

    @Test
    @DisplayName("Aprobar orden registra fecha y usuario autenticado (S26); sin autenticación el usuario queda null")
    void testAprobarOrdenRegistraFechaYUsuario() {
        when(ordenRepository.findById(1L)).thenReturn(Optional.of(orden));
        when(ordenRepository.save(any(Orden.class))).thenAnswer(invocation -> invocation.getArgument(0));
        try {
            org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                    new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                            "autorizador", null, java.util.List.of()));
            orden.setEstatus(EstatusOrden.ENVIADA);
            java.time.Instant antes = java.time.Instant.now();
            Orden resultado = ordenService.aprobarOrden(1L);
            assertEquals("autorizador", resultado.getUsuarioAprobacion());
            assertNotNull(resultado.getFechaAprobacion());
            assertFalse(resultado.getFechaAprobacion().isBefore(antes));
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }

        orden.setEstatus(EstatusOrden.ENVIADA);
        Orden sinUsuario = ordenService.aprobarOrden(1L);
        assertNull(sinUsuario.getUsuarioAprobacion());
        assertNotNull(sinUsuario.getFechaAprobacion());
    }

    @Test
    @DisplayName("Rechazar orden: ENVIADA → RECHAZADA con motivo")
    void testRechazarOrden() {
        orden.setEstatus(EstatusOrden.ENVIADA);
        String motivo = "Presupuesto no aprobado";

        when(ordenRepository.findById(1L)).thenReturn(Optional.of(orden));
        when(ordenRepository.save(any(Orden.class))).thenAnswer(invocation -> {
            Orden o = invocation.getArgument(0);
            o.setEstatus(EstatusOrden.RECHAZADA);
            o.setMotivoRechazo(motivo);
            return o;
        });

        Orden resultado = ordenService.rechazarOrden(1L, motivo);

        assertEquals(EstatusOrden.RECHAZADA, resultado.getEstatus());
        assertEquals(motivo, resultado.getMotivoRechazo());
        verify(ordenRepository).save(any(Orden.class));
    }

    @Test
    @DisplayName("No se puede rechazar sin motivo")
    void testRechazarOrdenSinMotivo() {
        orden.setEstatus(EstatusOrden.ENVIADA);
        when(ordenRepository.findById(1L)).thenReturn(Optional.of(orden));

        assertThrows(IllegalArgumentException.class, () -> ordenService.rechazarOrden(1L, ""));
        verify(ordenRepository, never()).save(any());
    }

    @Test
    @DisplayName("Corregir orden: RECHAZADA → BORRADOR")
    void testCorregirOrden() {
        orden.setEstatus(EstatusOrden.RECHAZADA);
        orden.setMotivoRechazo("Error anterior");

        when(ordenRepository.findById(1L)).thenReturn(Optional.of(orden));
        when(ordenRepository.save(any(Orden.class))).thenAnswer(invocation -> {
            Orden o = invocation.getArgument(0);
            o.setEstatus(EstatusOrden.BORRADOR);
            o.setMotivoRechazo(null);
            return o;
        });

        Orden resultado = ordenService.corregirOrden(1L, orden);

        assertEquals(EstatusOrden.BORRADOR, resultado.getEstatus());
        assertNull(resultado.getMotivoRechazo());
        verify(ordenRepository).save(any(Orden.class));
    }

    @Test
    @DisplayName("Solo se puede editar orden en BORRADOR")
    void testUpdateOrdenNoEnBorrador() {
        orden.setEstatus(EstatusOrden.ENVIADA);
        when(ordenRepository.findById(1L)).thenReturn(Optional.of(orden));

        assertThrows(IllegalStateException.class, () -> ordenService.updateOrden(1L, orden));
        verify(ordenRepository, never()).save(any());
    }

    @Test
    @DisplayName("Solo se puede eliminar orden en BORRADOR")
    void testDeleteOrdenNoEnBorrador() {
        orden.setEstatus(EstatusOrden.ENVIADA);
        when(ordenRepository.findById(1L)).thenReturn(Optional.of(orden));

        assertThrows(IllegalStateException.class, () -> ordenService.deleteOrden(1L));
        // any(Orden.class): JpaSpecificationExecutor también declara delete(DeleteSpecification)
        verify(ordenRepository, never()).delete(any(Orden.class));
    }
}
