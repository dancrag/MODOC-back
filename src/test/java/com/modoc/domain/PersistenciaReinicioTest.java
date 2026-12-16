package com.modoc.domain;

import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.PartidaMaterial;
import com.modoc.domain.entity.Rol;
import com.modoc.domain.entity.TipoOrden;
import com.modoc.domain.entity.Unidad;
import com.modoc.domain.entity.User;
import com.modoc.domain.repository.OrdenRepository;
import com.modoc.domain.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies that users and purchase orders survive an application restart
 * when the default (main) configuration points at a file-based database.
 */
class PersistenciaReinicioTest {

    @TempDir
    Path dataDir;

    private ConfigurableApplicationContext arrancar() {
        String url = "jdbc:h2:file:" + dataDir.resolve("modoc").toAbsolutePath();
        // Command-line args outrank application.properties (builder defaults do not)
        return new SpringApplicationBuilder(DomainApplication.class)
                .run("--spring.datasource.url=" + url, "--server.port=0");
    }

    @Test
    void usuariosYOrdenesSobrevivenAlReinicio() {
        try (ConfigurableApplicationContext ctx = arrancar()) {
            ctx.getBean(UserRepository.class).save(User.builder()
                    .usuario("persistente")
                    .email("persistente@modoc.com")
                    .password("hash")
                    .rol(Rol.COMPRADOR)
                    .activo(true)
                    .build());

            Orden orden = Orden.builder()
                    .folio("OC-2025-0001")
                    .tipo(TipoOrden.COMPRA)
                    .proveedor("Proveedor Persistente")
                    .fechaSolicitud(LocalDate.now())
                    .fechaRequerida(LocalDate.now().plusDays(5))
                    .build();
            PartidaMaterial partida = PartidaMaterial.builder()
                    .orden(orden)
                    .descripcion("Tornillos")
                    .cantidad(new BigDecimal("10"))
                    .unidad(Unidad.PZA)
                    .precioUnitario(new BigDecimal("2.50"))
                    .build();
            orden.getPartidasMaterial().add(partida);
            ctx.getBean(OrdenRepository.class).save(orden);
        }

        try (ConfigurableApplicationContext ctx = arrancar()) {
            UserRepository users = ctx.getBean(UserRepository.class);
            assertThat(users.findByUsuario("persistente")).isPresent();
            // Seeded users are not duplicated on restart
            assertThat(users.findAll()).hasSize(3);

            Orden orden = ctx.getBean(OrdenRepository.class).findByFolio("OC-2025-0001").orElseThrow();
            assertThat(orden.getProveedor()).isEqualTo("Proveedor Persistente");
            assertThat(orden.getPartidasMaterial()).hasSize(1);
            assertThat(orden.getPartidasMaterial().get(0).getDescripcion()).isEqualTo("Tornillos");
        }
    }
}
