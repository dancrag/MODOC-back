package com.modoc.domain.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs against a real servlet container so that error dispatches to /error
 * behave as in production (MockMvc does not perform error dispatches).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ErroresApiTest {

    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private String token;

    private HttpResponse<String> send(String method, String path, String body, String bearer) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (bearer != null) {
            b.header("Authorization", "Bearer " + bearer);
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @BeforeEach
    void login() throws Exception {
        HttpResponse<String> r = send("POST", "/auth/login",
                "{\"usuario\":\"danielcruz\",\"password\":\"password123\"}", null);
        assertThat(r.statusCode()).isEqualTo(200);
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(r.body());
        assertThat(m.find()).isTrue();
        token = m.group(1);
    }

    private String orden(String proveedorJson, String extra) {
        String hoy = LocalDate.now().toString();
        return "{\"proveedor\":" + proveedorJson + ",\"fechaSolicitud\":\"" + hoy + "\",\"fechaRequerida\":\"" + hoy
                + "\",\"tipo\":\"COMPRA\"" + extra
                + ",\"partidasMaterial\":[{\"descripcion\":\"X\",\"cantidad\":2,\"unidad\":\"PZA\",\"precioUnitario\":10}]}";
    }

    @Test
    void sinTokenResponde401() throws Exception {
        HttpResponse<String> r = send("POST", "/api/ordenes", orden("\"P\"", ""), null);
        assertThat(r.statusCode()).isEqualTo(401);
    }

    @Test
    void ordenSinTotalesSeCreaConTotalesCalculadosEnServidor() throws Exception {
        HttpResponse<String> r = send("POST", "/api/ordenes", orden("\"P\"", ""), token);
        assertThat(r.statusCode()).isEqualTo(201);
        assertThat(r.body()).contains("\"subtotal\":20.00", "\"iva\":3.20", "\"total\":23.20");
    }

    @Test
    void totalesDelClienteSeIgnoranYSeRecalculan() throws Exception {
        HttpResponse<String> r = send("POST", "/api/ordenes",
                orden("\"P\"", ",\"subtotal\":1,\"iva\":1,\"total\":1"), token);
        assertThat(r.statusCode()).isEqualTo(201);
        assertThat(r.body()).contains("\"total\":23.20");
    }

    @Test
    void datosInvalidosRespondenUn400ConMensaje() throws Exception {
        HttpResponse<String> r = send("POST", "/api/ordenes", orden("\"\"", ""), token);
        assertThat(r.statusCode()).isEqualTo(400);
        assertThat(r.body()).contains("\"status\":400", "Proveedor es obligatorio");
    }

    @Test
    void fechaRequeridaAnteriorResponde400ConMensaje() throws Exception {
        String hoy = LocalDate.now().toString();
        String body = "{\"proveedor\":\"P\",\"fechaSolicitud\":\"" + hoy + "\",\"fechaRequerida\":\"2000-01-01\",\"tipo\":\"COMPRA\","
                + "\"partidasMaterial\":[{\"descripcion\":\"X\",\"cantidad\":2,\"unidad\":\"PZA\",\"precioUnitario\":10}]}";
        HttpResponse<String> r = send("POST", "/api/ordenes", body, token);
        assertThat(r.statusCode()).isEqualTo(400);
        assertThat(r.body()).contains("\"status\":400", "Fecha requerida no puede ser anterior");
    }

    @Test
    void editarOrdenEnBorradorReemplazaPartidasYRecalculaTotales() throws Exception {
        HttpResponse<String> creada = send("POST", "/api/ordenes", orden("\"Original\"", ""), token);
        assertThat(creada.statusCode()).isEqualTo(201);
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(creada.body());
        assertThat(m.find()).isTrue();
        String id = m.group(1);

        String hoy = LocalDate.now().toString();
        String edicion = "{\"proveedor\":\"Editado\",\"fechaSolicitud\":\"" + hoy + "\",\"fechaRequerida\":\"" + hoy
                + "\",\"tipo\":\"COMPRA\",\"partidasMaterial\":[{\"descripcion\":\"Y\",\"cantidad\":3,\"unidad\":\"PZA\",\"precioUnitario\":10}]}";
        HttpResponse<String> r = send("PUT", "/api/ordenes/" + id, edicion, token);

        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).contains("\"proveedor\":\"Editado\"", "\"descripcion\":\"Y\"", "\"total\":34.80")
                .doesNotContain("\"descripcion\":\"X\"");
    }

    @Test
    void jsonMalformadoResponde400() throws Exception {
        HttpResponse<String> r = send("POST", "/api/ordenes", "{no es json", token);
        assertThat(r.statusCode()).isEqualTo(400);
    }

    @Test
    void comportamientoPrevio_listarConTokenResponde200() throws Exception {
        assertThat(send("GET", "/api/ordenes", null, token).statusCode()).isEqualTo(200);
    }

    @Test
    void comportamientoPrevio_loginConPasswordIncorrectoResponde401() throws Exception {
        HttpResponse<String> r = send("POST", "/auth/login",
                "{\"usuario\":\"danielcruz\",\"password\":\"mal\"}", null);
        assertThat(r.statusCode()).isEqualTo(401);
    }
}
