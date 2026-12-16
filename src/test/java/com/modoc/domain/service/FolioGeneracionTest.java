package com.modoc.domain.service;

import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.TipoOrden;
import com.modoc.domain.repository.OrdenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Folios must never repeat, even after deleting orders, because folio is unique
 * and data now persists across restarts.
 */
@SpringBootTest
@ActiveProfiles("test")
class FolioGeneracionTest {

    @Autowired
    private OrdenService ordenService;

    @Autowired
    private OrdenRepository ordenRepository;

    private final int year = LocalDate.now().getYear();

    @BeforeEach
    void limpiar() {
        ordenRepository.deleteAll();
    }

    private Orden nueva() {
        return Orden.builder()
                .tipo(TipoOrden.COMPRA)
                .proveedor("Proveedor")
                .fechaSolicitud(LocalDate.now())
                .fechaRequerida(LocalDate.now().plusDays(1))
                .build();
    }

    private String folio(int n) {
        return String.format("OC-%d-%04d", year, n);
    }

    @Test
    void primerFolioDelAnioEs0001() {
        assertThat(ordenService.createOrden(nueva()).getFolio()).isEqualTo(folio(1));
    }

    @Test
    void foliosConsecutivos() {
        ordenService.createOrden(nueva());
        assertThat(ordenService.createOrden(nueva()).getFolio()).isEqualTo(folio(2));
    }

    @Test
    void borrarUnaOrdenNoRepiteFolio() {
        ordenService.createOrden(nueva());
        Orden segunda = ordenService.createOrden(nueva());
        ordenService.createOrden(nueva());

        ordenService.deleteOrden(segunda.getId());

        assertThat(ordenService.createOrden(nueva()).getFolio()).isEqualTo(folio(4));
        assertThat(ordenRepository.count()).isEqualTo(3);
    }

    @Test
    void borrarLaUltimaOrdenNoRepiteSuFolioSiQuedanOtras() {
        ordenService.createOrden(nueva());
        Orden ultima = ordenService.createOrden(nueva());
        ordenService.deleteOrden(ultima.getId());
        ordenService.createOrden(nueva());

        assertThat(ordenRepository.findAll()).extracting(Orden::getFolio)
                .doesNotHaveDuplicates();
    }

    @Test
    void foliosDeAniosAnterioresNoCuentan() {
        Orden vieja = nueva();
        vieja.setFolio(String.format("OC-%d-0009", year - 1));
        ordenRepository.save(vieja);

        assertThat(ordenService.createOrden(nueva()).getFolio()).isEqualTo(folio(1));
    }
}
