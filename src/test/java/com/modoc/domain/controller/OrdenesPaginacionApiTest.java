package com.modoc.domain.controller;

import com.modoc.domain.entity.EstatusOrden;
import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.PartidaHoras;
import com.modoc.domain.entity.PartidaMaterial;
import com.modoc.domain.entity.TipoOrden;
import com.modoc.domain.entity.Unidad;
import com.modoc.domain.repository.OrdenRepository;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * S22: GET /api/ordenes paginado y filtrado en la base de datos.
 * Usa una base H2 en memoria propia para conocer exactamente las órdenes sembradas.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:modoc-paginacion;DB_CLOSE_DELAY=-1",
        "spring.jpa.properties.hibernate.session_factory.statement_inspector="
                + "com.modoc.domain.controller.SqlCapturadoInspector"
})
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ExtendWith(OutputCaptureExtension.class)
class OrdenesPaginacionApiTest {

    private static final List<String> CAMPOS_ERROR =
            List.of("timestamp", "status", "error", "message", "path", "details");
    private static final List<String> CAMPOS_PAGINA =
            List.of("content", "page", "size", "totalElements", "totalPages");

    /** Orden esperado por defecto: fechaSolicitud desc y, a igual fecha, id desc. */
    private static final List<String> TODAS_ORDENADAS = List.of(
            "Grupo ACME", "acme norte", "ACME Servicios", "Ferretería Sol", "Acme Industrial", "Papelera Luna",
            "Proveedor 12", "Proveedor 11", "Proveedor 10", "Proveedor 9", "Proveedor 8", "Proveedor 7");

    @LocalServerPort
    private int port;

    @Autowired
    private OrdenRepository ordenRepository;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private String token;

    @BeforeAll
    void sembrar() {
        ordenRepository.deleteAll();
        // Se guardan en este orden: los ids crecientes desempatan "ACME Servicios" (2) y "acme norte" (4)
        guardar(1, "Acme Industrial", EstatusOrden.ENVIADA, TipoOrden.COMPRA, "2024-01-10");
        guardar(2, "ACME Servicios", EstatusOrden.BORRADOR, TipoOrden.SERVICIO, "2024-03-05");
        guardar(3, "Ferretería Sol", EstatusOrden.ENVIADA, TipoOrden.COMPRA, "2024-02-01");
        guardar(4, "acme norte", EstatusOrden.APROBADA, TipoOrden.MIXTA, "2024-03-05");
        guardar(5, "Papelera Luna", EstatusOrden.RECHAZADA, TipoOrden.SERVICIO, "2023-12-31");
        guardar(6, "Grupo ACME", EstatusOrden.ENVIADA, TipoOrden.COMPRA, "2024-04-01");
        for (int i = 7; i <= 12; i++) {
            guardar(i, "Proveedor " + i, EstatusOrden.BORRADOR, TipoOrden.COMPRA, "2023-06-0" + (i - 6));
        }
    }

    private void guardar(int n, String proveedor, EstatusOrden estatus, TipoOrden tipo, String fecha) {
        LocalDate f = LocalDate.parse(fecha);
        Orden orden = Orden.builder()
                .folio(String.format("OC-2020-%04d", n))
                .proveedor(proveedor)
                .estatus(estatus)
                .tipo(tipo)
                .fechaSolicitud(f)
                .fechaRequerida(f.plusDays(10))
                .motivoRechazo(estatus == EstatusOrden.RECHAZADA ? "Sin presupuesto" : null)
                .build();
        if (tipo != TipoOrden.SERVICIO) {
            PartidaMaterial pm = PartidaMaterial.builder().descripcion("Material " + n)
                    .cantidad(new BigDecimal("2")).unidad(Unidad.PZA).precioUnitario(new BigDecimal("10.00"))
                    .orden(orden).build();
            pm.calcularImporte();
            orden.getPartidasMaterial().add(pm);
        }
        if (tipo != TipoOrden.COMPRA) {
            PartidaHoras ph = PartidaHoras.builder().actividad("Actividad " + n).persona("Ana")
                    .horas(new BigDecimal("3")).tarifaHora(new BigDecimal("100.00")).orden(orden).build();
            ph.calcularImporte();
            orden.getPartidasHoras().add(ph);
        }
        orden.recalcularTotales();
        ordenRepository.save(orden);
    }

    @BeforeEach
    void login() throws Exception {
        HttpResponse<String> r = send("/auth/login", "POST",
                "{\"usuario\":\"danielcruz\",\"password\":\"password123\"}", null);
        assertThat(r.statusCode()).isEqualTo(200);
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(r.body());
        assertThat(m.find()).isTrue();
        token = m.group(1);
    }

    private HttpResponse<String> send(String path, String method, String body, String authorization) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (authorization != null) {
            b.header("Authorization", authorization);
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String pathYQuery) throws Exception {
        return send(pathYQuery, "GET", null, "Bearer " + token);
    }

    /** Verifica 200, exactamente los 5 campos de la página y sus valores; devuelve los proveedores. */
    private List<String> assertPagina(String query, int page, int size, long totalElements, int totalPages)
            throws Exception {
        HttpResponse<String> r = get("/api/ordenes" + query);
        assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
        assertThat(r.headers().firstValue("Content-Type").orElse("")).contains("application/json");
        JsonNode body = json.readTree(r.body());
        assertThat(body.isObject()).as(r.body()).isTrue();
        assertThat(new ArrayList<>(body.propertyNames())).as(r.body()).containsExactlyInAnyOrderElementsOf(CAMPOS_PAGINA);
        assertThat(body.path("page").asInt()).isEqualTo(page);
        assertThat(body.path("size").asInt()).isEqualTo(size);
        assertThat(body.path("totalElements").asLong()).isEqualTo(totalElements);
        assertThat(body.path("totalPages").asInt()).isEqualTo(totalPages);
        assertThat(body.path("content").isArray()).isTrue();
        List<String> proveedores = new ArrayList<>();
        body.path("content").forEach(o -> proveedores.add(o.path("proveedor").asString()));
        return proveedores;
    }

    private void assertError400(String query, String message) throws Exception {
        HttpResponse<String> r = get("/api/ordenes" + query);
        assertThat(r.statusCode()).as(r.body()).isEqualTo(400);
        assertThat(r.headers().firstValue("Content-Type").orElse("")).contains("application/json");
        JsonNode body = json.readTree(r.body());
        assertThat(new ArrayList<>(body.propertyNames())).as(r.body()).containsExactlyInAnyOrderElementsOf(CAMPOS_ERROR);
        assertThat(Instant.parse(body.path("timestamp").asString())).isNotNull();
        assertThat(body.path("status").asInt()).isEqualTo(400);
        assertThat(body.path("error").asString()).isEqualTo("Bad Request");
        assertThat(body.path("message").asString()).isEqualTo(message);
        assertThat(body.path("path").asString()).isEqualTo("/api/ordenes");
        assertThat(body.path("details").isArray()).isTrue();
        assertThat(body.path("details").size()).isZero();
    }

    @Test
    void paginaPorDefectoEsLaPrimeraDeTamano10OrdenadaPorFechaYIdDescendente() throws Exception {
        assertThat(assertPagina("", 0, 10, 12, 2)).containsExactlyElementsOf(TODAS_ORDENADAS.subList(0, 10));
    }

    @Test
    void contenidoIncluyeOrdenDtoConPartidasYTotales() throws Exception {
        JsonNode body = json.readTree(get("/api/ordenes?proveedor=norte").body());
        JsonNode orden = body.path("content").path(0);
        assertThat(orden.path("folio").asString()).isEqualTo("OC-2020-0004");
        assertThat(orden.path("estatus").asString()).isEqualTo("APROBADA");
        assertThat(orden.path("tipo").asString()).isEqualTo("MIXTA");
        assertThat(orden.path("partidasMaterial").path(0).path("descripcion").asString()).isEqualTo("Material 4");
        assertThat(orden.path("partidasMaterial").path(0).path("importe").decimalValue()).isEqualByComparingTo("20.00");
        assertThat(orden.path("partidasHoras").path(0).path("actividad").asString()).isEqualTo("Actividad 4");
        assertThat(orden.path("total").decimalValue()).isEqualByComparingTo("371.20");
    }

    @Test
    void navegaPaginasConPageYSize() throws Exception {
        assertThat(assertPagina("?page=1", 1, 10, 12, 2)).containsExactlyElementsOf(TODAS_ORDENADAS.subList(10, 12));
        assertThat(assertPagina("?page=0&size=5", 0, 5, 12, 3)).containsExactlyElementsOf(TODAS_ORDENADAS.subList(0, 5));
        assertThat(assertPagina("?page=1&size=5", 1, 5, 12, 3)).containsExactlyElementsOf(TODAS_ORDENADAS.subList(5, 10));
        assertThat(assertPagina("?page=2&size=5", 2, 5, 12, 3)).containsExactlyElementsOf(TODAS_ORDENADAS.subList(10, 12));
        assertThat(assertPagina("?page=3&size=5", 3, 5, 12, 3)).isEmpty();
        assertThat(assertPagina("?size=1", 0, 1, 12, 12)).containsExactly("Grupo ACME");
    }

    @Test
    void filtraPorProveedorParcialSinDistinguirMayusculasYRecortandoEspacios() throws Exception {
        List<String> acme = List.of("Grupo ACME", "acme norte", "ACME Servicios", "Acme Industrial");
        assertThat(assertPagina("?proveedor=acme", 0, 10, 4, 1)).containsExactlyElementsOf(acme);
        assertThat(assertPagina("?proveedor=%20%20aCmE%20", 0, 10, 4, 1)).containsExactlyElementsOf(acme);
        assertThat(assertPagina("?proveedor=RRETER", 0, 10, 1, 1)).containsExactly("Ferretería Sol");
        // En blanco = sin filtro; los comodines de LIKE se tratan como texto literal
        assertThat(assertPagina("?proveedor=%20%20", 0, 10, 12, 2)).hasSize(10);
        assertThat(assertPagina("?proveedor=%25", 0, 10, 0, 0)).isEmpty();
        assertThat(assertPagina("?proveedor=_", 0, 10, 0, 0)).isEmpty();
    }

    @Test
    void filtraPorEstatusExacto() throws Exception {
        assertThat(assertPagina("?estatus=ENVIADA", 0, 10, 3, 1))
                .containsExactly("Grupo ACME", "Ferretería Sol", "Acme Industrial");
        assertThat(assertPagina("?estatus=RECHAZADA", 0, 10, 1, 1)).containsExactly("Papelera Luna");
        assertThat(assertPagina("?estatus=BORRADOR&size=3&page=1", 1, 3, 7, 3))
                .containsExactly("Proveedor 10", "Proveedor 9", "Proveedor 8");
    }

    @Test
    void filtraPorTipoExacto() throws Exception {
        assertThat(assertPagina("?tipo=SERVICIO", 0, 10, 2, 1)).containsExactly("ACME Servicios", "Papelera Luna");
        assertThat(assertPagina("?tipo=MIXTA", 0, 10, 1, 1)).containsExactly("acme norte");
    }

    @Test
    void combinaFiltros() throws Exception {
        assertThat(assertPagina("?proveedor=acme&estatus=ENVIADA&tipo=COMPRA", 0, 10, 2, 1))
                .containsExactly("Grupo ACME", "Acme Industrial");
        assertThat(assertPagina("?proveedor=acme&estatus=BORRADOR", 0, 10, 1, 1)).containsExactly("ACME Servicios");
        assertThat(assertPagina("?estatus=ENVIADA&tipo=SERVICIO", 0, 10, 0, 0)).isEmpty();
    }

    @Test
    void resultadoVacioDevuelvePaginaSinElementos() throws Exception {
        assertThat(assertPagina("?proveedor=noexiste", 0, 10, 0, 0)).isEmpty();
    }

    @Test
    void sizeMayorA100SeLimitaA100() throws Exception {
        assertThat(assertPagina("?size=500", 0, 100, 12, 1)).containsExactlyElementsOf(TODAS_ORDENADAS);
        assertThat(assertPagina("?size=100", 0, 100, 12, 1)).hasSize(12);
    }

    @Test
    void parametrosInvalidosResponden400ConFormatoEstandar() throws Exception {
        assertError400("?page=-1", "El parámetro 'page' debe ser mayor o igual a 0");
        assertError400("?size=0", "El parámetro 'size' debe ser mayor o igual a 1");
        assertError400("?size=-5", "El parámetro 'size' debe ser mayor o igual a 1");
        assertError400("?estatus=FOO",
                "Estatus no válido. Valores permitidos: BORRADOR, ENVIADA, RECHAZADA, APROBADA");
        assertError400("?estatus=enviada",
                "Estatus no válido. Valores permitidos: BORRADOR, ENVIADA, RECHAZADA, APROBADA");
        assertError400("?tipo=BAR", "Tipo no válido. Valores permitidos: COMPRA, SERVICIO, MIXTA");
        assertError400("?page=abc", "El parámetro 'page' tiene un formato inválido");
        assertError400("?size=abc", "El parámetro 'size' tiene un formato inválido");
    }

    @Test
    void sinTokenResponde401() throws Exception {
        HttpResponse<String> r = send("/api/ordenes?page=0&size=10", "GET", null, null);
        assertThat(r.statusCode()).isEqualTo(401);
        assertThat(json.readTree(r.body()).path("message").asString())
                .isEqualTo("Se requiere autenticación: token ausente o inválido");
    }

    @Test
    void paginaYFiltraEnLaConsultaSqlSinNMasUnoNiPaginadoEnMemoria(CapturedOutput output) throws Exception {
        SqlCapturadoInspector.SQL.clear();
        // Página completa: Spring Data solo lanza el conteo cuando no puede deducir el total
        assertThat(assertPagina("?page=0&size=3&proveedor=acme", 0, 3, 4, 2))
                .containsExactly("Grupo ACME", "acme norte", "ACME Servicios");
        List<String> sql = SqlCapturadoInspector.SQL.stream().map(String::toLowerCase).toList();

        List<String> deOrdenes = sql.stream().filter(s -> s.matches("(?s).*\\bfrom ordenes\\b.*")).toList();
        // Una consulta de datos y una de conteo; ambas filtran en la base de datos
        assertThat(deOrdenes).as(sql.toString()).hasSize(2);
        assertThat(deOrdenes).as(sql.toString()).allMatch(s -> s.contains("like"));
        assertThat(deOrdenes).as(sql.toString()).anyMatch(s -> s.contains("count("));
        String datos = deOrdenes.stream().filter(s -> !s.contains("count(")).findFirst().orElseThrow();
        assertThat(datos).as(datos).containsPattern("offset|fetch first|limit");
        assertThat(datos).as(datos).contains("order by").doesNotContain("partidas_");

        // Partidas por lotes: a lo sumo una consulta por colección, no una por orden
        assertThat(sql.stream().filter(s -> s.contains("from partidas_material")).count()).as(sql.toString()).isLessThanOrEqualTo(1);
        assertThat(sql.stream().filter(s -> s.contains("from partidas_horas")).count()).as(sql.toString()).isLessThanOrEqualTo(1);

        assertThat(output.getAll()).doesNotContain("HHH90003004").doesNotContain("applying in memory");
    }

    @Test
    void partidasDeUnaPaginaCompletaSeCarganPorLotes() throws Exception {
        SqlCapturadoInspector.SQL.clear();
        assertThat(assertPagina("?size=12", 0, 12, 12, 1)).hasSize(12);
        List<String> sql = SqlCapturadoInspector.SQL.stream().map(String::toLowerCase).toList();
        assertThat(sql.stream().filter(s -> s.contains("from partidas_material")).count()).as(sql.toString()).isLessThanOrEqualTo(1);
        assertThat(sql.stream().filter(s -> s.contains("from partidas_horas")).count()).as(sql.toString()).isLessThanOrEqualTo(1);
    }
}
