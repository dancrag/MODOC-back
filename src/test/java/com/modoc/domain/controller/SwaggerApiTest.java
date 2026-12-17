package com.modoc.domain.controller;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * La documentación OpenAPI/Swagger es pública (sin token) y no relaja la seguridad de /api/**.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class SwaggerApiTest {

    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .GET()
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void apiDocsSinTokenResponde200ConRutasSeguridadYTitulo() throws Exception {
        HttpResponse<String> r = get("/v3/api-docs");
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.headers().firstValue("Content-Type").orElse("")).contains("application/json");
        assertThat(r.body()).contains(
                "\"/auth/login\"",
                "\"/api/ordenes\"",
                "\"/api/ordenes/{id}/rechazar\"",
                "\"bearerAuth\"",
                "\"title\":\"MODOC API\"");
    }

    @Test
    void apiDocsOcultaLaReferenciaInversaOrdenYDocumentaErrores() throws Exception {
        JsonNode doc = JsonMapper.builder().build().readTree(get("/v3/api-docs").body());
        JsonNode schemas = doc.path("components").path("schemas");
        assertThat(schemas.path("PartidaMaterial").path("properties").has("descripcion")).isTrue();
        assertThat(schemas.path("PartidaMaterial").path("properties").has("orden")).isFalse();
        assertThat(schemas.path("PartidaHoras").path("properties").has("actividad")).isTrue();
        assertThat(schemas.path("PartidaHoras").path("properties").has("orden")).isFalse();
        assertThat(schemas.has("ErrorResponse")).isTrue();
        assertThat(schemas.path("Orden").path("properties").path("folio").path("example").asString())
                .isEqualTo("OC-2025-0001");
        assertThat(doc.path("paths").path("/api/ordenes").path("get").path("security").toString())
                .contains("bearerAuth");
    }

    @Test
    void swaggerUiSinTokenResponde200() throws Exception {
        HttpResponse<String> r = get("/swagger-ui/index.html");
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).containsIgnoringCase("swagger");
    }

    @Test
    void comportamientoPrevio_apiOrdenesSinTokenResponde401() throws Exception {
        assertThat(get("/api/ordenes").statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> postJson(String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode respuestasDocumentadas(String path, String metodo) throws Exception {
        JsonNode doc = JsonMapper.builder().build().readTree(get("/v3/api-docs").body());
        return doc.path("paths").path(path).path(metodo).path("responses");
    }

    @Test
    void errorResponseDocumentaElFormatoEstandarYLosErroresLoReferencian() throws Exception {
        JsonNode doc = JsonMapper.builder().build().readTree(get("/v3/api-docs").body());
        JsonNode props = doc.path("components").path("schemas").path("ErrorResponse").path("properties");
        java.util.List<String> campos = new java.util.ArrayList<>(props.propertyNames());
        assertThat(campos).containsExactlyInAnyOrder("timestamp", "status", "error", "message", "path", "details");
        assertThat(props.path("details").path("type").asString()).isEqualTo("array");
        String ref = "#/components/schemas/ErrorResponse";
        String[][] casos = {
                {"/auth/login", "post", "401"}, {"/auth/register", "post", "409"}, {"/auth/register", "post", "400"},
                {"/auth/me", "get", "400"}, {"/auth/me", "get", "401"}, {"/api/ordenes", "get", "401"},
                {"/api/ordenes/{id}", "get", "404"}, {"/api/ordenes/{id}", "delete", "400"},
                {"/api/ordenes/{id}/enviar", "put", "400"}, {"/api/ordenes/{id}/rechazar", "put", "400"}};
        for (String[] c : casos) {
            assertThat(respuestasDocumentadas(c[0], c[1]).path(c[2]).path("content").path("application/json")
                    .path("schema").path("$ref").asString()).as(String.join(" ", c)).isEqualTo(ref);
        }
    }

    @Test
    void listarOrdenesDocumentaParametrosDePaginaYFiltrosYElEsquemaDePagina() throws Exception {
        JsonNode doc = JsonMapper.builder().build().readTree(get("/v3/api-docs").body());
        JsonNode get = doc.path("paths").path("/api/ordenes").path("get");
        java.util.Map<String, JsonNode> params = new java.util.HashMap<>();
        get.path("parameters").forEach(p -> params.put(p.path("name").asString(), p));
        assertThat(params.keySet()).containsExactlyInAnyOrder("page", "size", "proveedor", "estatus", "tipo");
        params.values().forEach(p -> {
            assertThat(p.path("in").asString()).isEqualTo("query");
            assertThat(p.path("required").asBoolean(false)).isFalse();
        });
        assertThat(params.get("page").path("schema").path("default").asInt()).isZero();
        assertThat(params.get("size").path("schema").path("default").asInt()).isEqualTo(10);
        assertThat(params.get("size").path("schema").path("maximum").asInt()).isEqualTo(100);
        assertThat(params.get("estatus").path("schema").path("enum").toString())
                .contains("BORRADOR", "ENVIADA", "RECHAZADA", "APROBADA");
        assertThat(params.get("tipo").path("schema").path("enum").toString()).contains("COMPRA", "SERVICIO", "MIXTA");

        String ref = get.path("responses").path("200").path("content").path("application/json")
                .path("schema").path("$ref").asString();
        assertThat(ref).as(get.path("responses").toString()).startsWith("#/components/schemas/");
        JsonNode pagina = doc.path("components").path("schemas").path(ref.substring("#/components/schemas/".length()));
        JsonNode props = pagina.path("properties");
        assertThat(new java.util.ArrayList<>(props.propertyNames()))
                .containsExactlyInAnyOrder("content", "page", "size", "totalElements", "totalPages");
        assertThat(props.path("content").path("items").path("$ref").asString()).isEqualTo("#/components/schemas/OrdenDTO");
        assertThat(get.path("responses").path("400").path("content").path("application/json")
                .path("schema").path("$ref").asString()).isEqualTo("#/components/schemas/ErrorResponse");
    }

    @Test
    void elEsquemaDocumentadoDePaginaCoincideConLaRespuestaReal() {
        java.util.function.Function<Class<?>, java.util.List<String>> campos = c ->
                java.util.Arrays.stream(c.getRecordComponents()).map(java.lang.reflect.RecordComponent::getName).toList();
        assertThat(campos.apply(com.modoc.domain.dto.PaginaOrdenesDTO.class))
                .containsExactlyElementsOf(campos.apply(com.modoc.domain.dto.PaginaDTO.class));
    }

    @Test
    void authMeSinCabeceraDocumentaElCodigoReal() throws Exception {
        int real = get("/auth/me").statusCode();
        assertThat(real).isEqualTo(400);
        assertThat(respuestasDocumentadas("/auth/me", "get").has(String.valueOf(real))).isTrue();
    }

    @Test
    void loginConJsonInvalidoDocumentaElCodigoReal() throws Exception {
        int real = postJson("/auth/login", "{no es json").statusCode();
        assertThat(real).isEqualTo(400);
        assertThat(respuestasDocumentadas("/auth/login", "post").has(String.valueOf(real))).isTrue();
    }

    @Test
    void soloLasRutasDeDocumentacionSonPublicas() throws Exception {
        assertThat(get("/v3/api-docs/swagger-config").statusCode()).isEqualTo(200);
        assertThat(get("/api/ordenes/1").statusCode()).isEqualTo(401);
        assertThat(get("/otro").statusCode()).isEqualTo(401);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "/v3/api-docs/../api/ordenes", "/v3/api-docs/%2e%2e/api/ordenes",
            "/swagger-ui/..;/api/ordenes", "/v3/api-docs;/../api/ordenes", "/swagger-ui/../../api/ordenes/1"})
    void lasRutasTrampaConPrefijoSwaggerNoLleganAApi(String path) throws Exception {
        // Petición cruda: el cliente HTTP de Java normalizaría el path antes de enviarlo.
        // Protege el firewall de Spring Security (rechaza .., %2e y ;), no el matcher:
        // la amplitud del matcher la cubre elMatcherNoSeAmpliaMasAllaDeLasRutasDeDocumentacion.
        try (java.net.Socket socket = new java.net.Socket("127.0.0.1", port)) {
            socket.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n").getBytes());
            String status = new String(socket.getInputStream().readAllBytes()).split("\r\n", 2)[0];
            assertThat(status).doesNotContain(" 200");
        }
    }

    @Test
    void elMatcherNoSeAmpliaMasAllaDeLasRutasDeDocumentacion() throws Exception {
        // Rutas hermanas bajo /v3 y prefijos parecidos siguen protegidas (401), no 404/200
        assertThat(get("/v3/otro").statusCode()).isEqualTo(401);
        assertThat(get("/v3/api-docsX").statusCode()).isEqualTo(401);
        assertThat(get("/swagger-uiX/index.html").statusCode()).isEqualTo(401);
        assertThat(get("/swagger-ui.htmlX").statusCode()).isEqualTo(401);
    }
}
