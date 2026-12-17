package com.modoc.domain.controller;

import com.modoc.domain.entity.EstatusOrden;
import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.PartidaMaterial;
import com.modoc.domain.entity.TipoOrden;
import com.modoc.domain.entity.Unidad;
import com.modoc.domain.repository.OrdenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * S25: GET /api/ordenes/{id}/pdf exporta a PDF solo órdenes APROBADAS.
 * S26: al aprobar se guardan fechaAprobacion y usuarioAprobacion y se exponen en OrdenDTO.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:modoc-pdf;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("test")
class OrdenPdfApiTest {

    private static final List<String> CAMPOS_ERROR =
            List.of("timestamp", "status", "error", "message", "path", "details");
    private static final String MENSAJE_409 = "Solo se pueden exportar órdenes APROBADAS";
    /** Accept que envía HttpClient de Angular por defecto con responseType blob. */
    private static final String ACCEPT_ANGULAR = "application/json, text/plain, */*";

    @LocalServerPort
    private int port;

    @Autowired
    private OrdenRepository ordenRepository;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private String tokenComprador;
    private String tokenAutorizador;

    @BeforeEach
    void login() throws Exception {
        tokenComprador = token("danielcruz");
        tokenAutorizador = token("autorizador");
    }

    private String token(String usuario) throws Exception {
        HttpResponse<String> r = send("POST", "/auth/login",
                "{\"usuario\":\"" + usuario + "\",\"password\":\"password123\"}", null, null);
        assertThat(r.statusCode()).isEqualTo(200);
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(r.body());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private HttpRequest.Builder request(String method, String path, String body, String token, String accept) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        if (accept != null) {
            b.header("Accept", accept);
        }
        return b;
    }

    private HttpResponse<String> send(String method, String path, String body, String token, String accept)
            throws Exception {
        return http.send(request(method, path, body, token, accept).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<byte[]> pdf(String id, String token, String accept) throws Exception {
        return http.send(request("GET", "/api/ordenes/" + id + "/pdf", null, token, accept).build(),
                HttpResponse.BodyHandlers.ofByteArray());
    }

    private static final String ORDEN_MIXTA = "{\"tipo\":\"MIXTA\",\"proveedor\":\"Ferretería Núñez\","
            + "\"fechaSolicitud\":\"" + LocalDate.now() + "\",\"fechaRequerida\":\"" + LocalDate.now().plusDays(5) + "\","
            + "\"observaciones\":\"Entregar en almacén\","
            + "\"partidasMaterial\":["
            + "{\"descripcion\":\"Tornillo hexagonal\",\"cantidad\":1000,\"unidad\":\"PZA\",\"precioUnitario\":1.50},"
            + "{\"descripcion\":\"Cable eléctrico\",\"cantidad\":2.5,\"unidad\":\"M\",\"precioUnitario\":100}],"
            + "\"partidasHoras\":["
            + "{\"actividad\":\"Instalación de cableado\",\"persona\":\"Juan Pérez\",\"horas\":8,\"tarifaHora\":350}]}";

    /** Crea la orden (comprador) y la deja en BORRADOR; devuelve su JSON. */
    private JsonNode crear() throws Exception {
        HttpResponse<String> r = send("POST", "/api/ordenes", ORDEN_MIXTA, tokenComprador, null);
        assertThat(r.statusCode()).as(r.body()).isEqualTo(201);
        return json.readTree(r.body());
    }

    private JsonNode transicion(String id, String accion, String body, String token) throws Exception {
        HttpResponse<String> r = send("PUT", "/api/ordenes/" + id + "/" + accion, body, token, null);
        assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
        return json.readTree(r.body());
    }

    private JsonNode crearEnviarYAprobar() throws Exception {
        String id = crear().path("id").asString();
        transicion(id, "enviar", null, tokenComprador);
        return transicion(id, "aprobar", null, tokenAutorizador);
    }

    private static String texto(byte[] pdf) throws Exception {
        PdfReader reader = new PdfReader(pdf);
        try {
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i <= reader.getNumberOfPages(); i++) {
                sb.append(extractor.getTextFromPage(i)).append('\n');
            }
            return sb.toString();
        } finally {
            reader.close();
        }
    }

    private void assertError(int status, String error, String message, String path,
                             HttpResponse<?> r, String cuerpo) {
        assertThat(r.statusCode()).as(cuerpo).isEqualTo(status);
        assertThat(r.headers().firstValue("Content-Type").orElse("")).contains("application/json");
        JsonNode body = json.readTree(cuerpo);
        assertThat(new ArrayList<>(body.propertyNames())).as(cuerpo).containsExactlyInAnyOrderElementsOf(CAMPOS_ERROR);
        assertThat(Instant.parse(body.path("timestamp").asString())).isNotNull();
        assertThat(body.path("status").asInt()).isEqualTo(status);
        assertThat(body.path("error").asString()).isEqualTo(error);
        assertThat(body.path("message").asString()).isEqualTo(message);
        assertThat(body.path("path").asString()).isEqualTo(path);
        assertThat(body.path("details").isArray()).isTrue();
        assertThat(body.path("details").size()).isZero();
    }

    private void assertErrorPdf(String id, String token, String accept, int status, String error, String message)
            throws Exception {
        HttpResponse<byte[]> r = pdf(id, token, accept);
        assertError(status, error, message, "/api/ordenes/" + id + "/pdf", r,
                new String(r.body(), StandardCharsets.UTF_8));
    }

    @Test
    void ordenAprobadaSeDescargaComoPdfConTodosSusDetalles() throws Exception {
        JsonNode aprobada = crearEnviarYAprobar();
        String id = aprobada.path("id").asString();
        String folio = aprobada.path("folio").asString();

        HttpResponse<byte[]> r = pdf(id, tokenComprador, "application/pdf");

        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.headers().firstValue("Content-Type").orElse("")).startsWith("application/pdf");
        assertThat(r.headers().firstValue("Content-Disposition").orElse(""))
                .isEqualTo("attachment; filename=\"" + folio + ".pdf\"");
        assertThat(new String(r.body(), 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");

        String texto = texto(r.body());
        assertThat(texto).contains(
                "MODOC — Orden de Compra",
                folio,
                "APROBADA",
                "Ferretería Núñez",
                "MIXTA",
                "Entregar en almacén",
                "Partidas de material",
                "Tornillo hexagonal",
                "Cable eléctrico",
                "Partidas de horas",
                "Instalación de cableado",
                "Juan Pérez",
                "$1,500.00",
                "$250.00",
                "$2,800.00",
                "$4,550.00",
                "$728.00",
                "$5,278.00",
                "Subtotal",
                "IVA (16%)",
                "Total");
        assertThat(texto).containsPattern("Aprobada por: autorizador el \\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2}");
        assertThat(texto).doesNotContain("sin registro");
    }

    @Test
    void conAcceptDeAngularTambienDescargaElPdf() throws Exception {
        String id = crearEnviarYAprobar().path("id").asString();
        HttpResponse<byte[]> r = pdf(id, tokenComprador, ACCEPT_ANGULAR);
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.headers().firstValue("Content-Type").orElse("")).startsWith("application/pdf");
        assertThat(new String(r.body(), 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");
    }

    @Test
    void alAprobarSeGuardanFechaYUsuarioDeAprobacion() throws Exception {
        JsonNode creada = crear();
        String id = creada.path("id").asString();
        assertThat(creada.path("fechaAprobacion").isNull()).as(creada.toString()).isTrue();
        assertThat(creada.path("usuarioAprobacion").isNull()).as(creada.toString()).isTrue();
        JsonNode enviada = transicion(id, "enviar", null, tokenComprador);
        assertThat(enviada.path("fechaAprobacion").isNull()).isTrue();
        assertThat(enviada.path("usuarioAprobacion").isNull()).isTrue();

        Instant antes = Instant.now().minusSeconds(1);
        JsonNode aprobada = transicion(id, "aprobar", null, tokenAutorizador);
        Instant despues = Instant.now().plusSeconds(1);
        assertThat(aprobada.path("usuarioAprobacion").asString()).isEqualTo("autorizador");
        assertThat(Instant.parse(aprobada.path("fechaAprobacion").asString())).isBetween(antes, despues);

        JsonNode leida = json.readTree(send("GET", "/api/ordenes/" + id, null, tokenComprador, null).body());
        assertThat(leida.path("usuarioAprobacion").asString()).isEqualTo("autorizador");
        assertThat(Instant.parse(leida.path("fechaAprobacion").asString())).isBetween(antes, despues);
        assertThat(leida.path("estatus").asString()).isEqualTo("APROBADA");
    }

    @Test
    void comportamientoPrevio_rechazarYCorregirNoRegistranAprobacion() throws Exception {
        String id = crear().path("id").asString();
        transicion(id, "enviar", null, tokenComprador);
        JsonNode rechazada = transicion(id, "rechazar", "{\"motivo\":\"Sin presupuesto\"}", tokenAutorizador);
        assertThat(rechazada.path("estatus").asString()).isEqualTo("RECHAZADA");
        assertThat(rechazada.path("motivoRechazo").asString()).isEqualTo("Sin presupuesto");
        assertThat(rechazada.path("fechaAprobacion").isNull()).isTrue();
        assertThat(rechazada.path("usuarioAprobacion").isNull()).isTrue();
        JsonNode corregida = transicion(id, "corregir", ORDEN_MIXTA, tokenComprador);
        assertThat(corregida.path("estatus").asString()).isEqualTo("BORRADOR");
        assertThat(corregida.path("fechaAprobacion").isNull()).isTrue();
        assertThat(corregida.path("usuarioAprobacion").isNull()).isTrue();
    }

    @Test
    void ordenNoAprobadaResponde409ConFormatoEstandarConCualquierAccept() throws Exception {
        String borrador = crear().path("id").asString();
        String enviada = crear().path("id").asString();
        transicion(enviada, "enviar", null, tokenComprador);
        String rechazada = crear().path("id").asString();
        transicion(rechazada, "enviar", null, tokenComprador);
        transicion(rechazada, "rechazar", "{\"motivo\":\"No procede\"}", tokenAutorizador);

        for (String id : List.of(borrador, enviada, rechazada)) {
            for (String accept : new String[]{null, "application/pdf", ACCEPT_ANGULAR, "application/json"}) {
                assertErrorPdf(id, tokenComprador, accept, 409, "Conflict", MENSAJE_409);
            }
        }
    }

    @Test
    void ordenInexistenteResponde404ConFormatoEstandar() throws Exception {
        assertErrorPdf("999999", tokenComprador, "application/pdf", 404, "Not Found", "Orden no encontrada");
        assertErrorPdf("999999", tokenComprador, null, 404, "Not Found", "Orden no encontrada");
    }

    @Test
    void sinTokenResponde401ConFormatoEstandar() throws Exception {
        String id = crearEnviarYAprobar().path("id").asString();
        assertErrorPdf(id, null, "application/pdf", 401, "Unauthorized",
                "Se requiere autenticación: token ausente o inválido");
    }

    @Test
    void idNoNumericoResponde400ConFormatoEstandar() throws Exception {
        assertErrorPdf("abc", tokenComprador, "application/pdf", 400, "Bad Request",
                "El parámetro 'id' tiene un formato inválido");
    }

    @Test
    void ordenAprobadaAntesDelCambioMuestraSinRegistroYSinPartidas() throws Exception {
        LocalDate hoy = LocalDate.now();
        Orden orden = Orden.builder()
                .folio("OC-2019-0001")
                .tipo(TipoOrden.COMPRA)
                .proveedor("Papelería Antigua")
                .fechaSolicitud(hoy)
                .fechaRequerida(hoy)
                .estatus(EstatusOrden.APROBADA)
                .build();
        PartidaMaterial pm = PartidaMaterial.builder().descripcion("Hojas carta").cantidad(new BigDecimal("3"))
                .unidad(Unidad.CAJA).precioUnitario(new BigDecimal("1234.56")).orden(orden).build();
        pm.calcularImporte();
        orden.getPartidasMaterial().add(pm);
        orden.recalcularTotales();
        Orden guardada = ordenRepository.save(orden);
        assertThat(guardada.getFechaAprobacion()).isNull();
        assertThat(guardada.getUsuarioAprobacion()).isNull();

        HttpResponse<byte[]> r = pdf(String.valueOf(guardada.getId()), tokenComprador, "application/pdf");
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.headers().firstValue("Content-Disposition").orElse(""))
                .isEqualTo("attachment; filename=\"OC-2019-0001.pdf\"");
        String texto = texto(r.body());
        assertThat(texto).contains("Aprobación: sin registro", "Papelería Antigua", "Hojas carta",
                "$3,703.68", "$592.59", "$4,296.27", "Observaciones: —", "Sin partidas");
        assertThat(texto).doesNotContain("Aprobada por");
    }

    @Test
    void corsExponeContentDispositionAlFrontend() throws Exception {
        String id = crearEnviarYAprobar().path("id").asString();
        HttpResponse<byte[]> r = http.send(request("GET", "/api/ordenes/" + id + "/pdf", null, tokenComprador,
                        "application/pdf").header("Origin", "http://localhost:4200").build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.headers().firstValue("Access-Control-Allow-Origin").orElse("")).isEqualTo("http://localhost:4200");
        assertThat(r.headers().allValues("Access-Control-Expose-Headers").toString()).contains("Content-Disposition");
    }

    @Test
    void swaggerDocumentaElEndpointPdf() throws Exception {
        JsonNode doc = json.readTree(send("GET", "/v3/api-docs", null, null, null).body());
        JsonNode get = doc.path("paths").path("/api/ordenes/{id}/pdf").path("get");
        assertThat(get.isMissingNode()).as(doc.path("paths").toString()).isFalse();
        JsonNode respuestas = get.path("responses");
        assertThat(respuestas.path("200").path("content").has("application/pdf")).as(respuestas.toString()).isTrue();
        assertThat(respuestas.path("200").path("content").path("application/pdf").path("schema").path("format")
                .asString()).isEqualTo("binary");
        for (String codigo : List.of("400", "401", "404", "409")) {
            assertThat(respuestas.path(codigo).path("content").path("application/json").path("schema")
                    .path("$ref").asString()).as(codigo).endsWith("/ErrorResponse");
        }
        JsonNode props = doc.path("components").path("schemas").path("OrdenDTO").path("properties");
        assertThat(props.path("fechaAprobacion").path("format").asString()).isEqualTo("date-time");
        assertThat(props.path("fechaAprobacion").path("readOnly").asBoolean()).isTrue();
        assertThat(props.path("usuarioAprobacion").path("readOnly").asBoolean()).isTrue();
    }
}
