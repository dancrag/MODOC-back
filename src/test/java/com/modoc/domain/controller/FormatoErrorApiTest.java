package com.modoc.domain.controller;

import com.modoc.domain.entity.User;
import com.modoc.domain.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * S19: todas las respuestas de error usan el formato estándar
 * {timestamp, status, error, message, path, details[]} con Content-Type application/json.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class FormatoErrorApiTest {

    private static final List<String> CAMPOS =
            List.of("timestamp", "status", "error", "message", "path", "details");

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();
    private String token;

    private HttpResponse<String> send(String method, String path, String body, String authorization) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (authorization != null) {
            b.header("Authorization", authorization);
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> conToken(String method, String path, String body) throws Exception {
        return send(method, path, body, "Bearer " + token);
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

    private static String usuarioUnico() {
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static String orden(String proveedorJson, String extra) {
        String hoy = LocalDate.now().toString();
        return "{" + extra + "\"proveedor\":" + proveedorJson + ",\"fechaSolicitud\":\"" + hoy
                + "\",\"fechaRequerida\":\"" + hoy + "\",\"tipo\":\"COMPRA\""
                + ",\"partidasMaterial\":[{\"descripcion\":\"X\",\"cantidad\":2,\"unidad\":\"PZA\",\"precioUnitario\":10}]}";
    }

    private String crearOrden() throws Exception {
        HttpResponse<String> r = conToken("POST", "/api/ordenes", orden("\"P\"", ""));
        assertThat(r.statusCode()).isEqualTo(201);
        return json.readTree(r.body()).path("id").asString();
    }

    /** Verifica status, Content-Type, exactamente los 6 campos y sus valores. */
    private JsonNode assertError(HttpResponse<String> r, int status, String error, String message,
                                 String path, List<String> details) {
        assertThat(r.statusCode()).as(r.body()).isEqualTo(status);
        assertThat(r.headers().firstValue("Content-Type").orElse("")).contains("application/json");
        JsonNode body = json.readTree(r.body());
        List<String> campos = new ArrayList<>(body.propertyNames());
        assertThat(campos).as(r.body()).containsExactlyInAnyOrderElementsOf(CAMPOS);
        assertThat(Instant.parse(body.path("timestamp").asString())).isNotNull();
        assertThat(body.path("status").isInt()).isTrue();
        assertThat(body.path("status").asInt()).isEqualTo(status);
        assertThat(body.path("error").asString()).isEqualTo(error);
        assertThat(body.path("message").asString()).isEqualTo(message);
        assertThat(body.path("path").asString()).isEqualTo(path);
        assertThat(body.path("details").isArray()).isTrue();
        List<String> detalles = new ArrayList<>();
        body.path("details").forEach(d -> detalles.add(d.asString()));
        assertThat(detalles).containsExactlyElementsOf(details);
        return body;
    }

    @Test
    void validacionResponde400ConDetallesOrdenados() throws Exception {
        String hoy = LocalDate.now().toString();
        String body = "{\"proveedor\":\"\",\"fechaSolicitud\":\"" + hoy + "\",\"fechaRequerida\":\"" + hoy + "\","
                + "\"partidasMaterial\":[{\"descripcion\":\"X\",\"cantidad\":2,\"unidad\":\"PZA\",\"precioUnitario\":10}]}";
        assertError(conToken("POST", "/api/ordenes", body), 400, "Bad Request",
                "Los datos enviados no son válidos", "/api/ordenes",
                List.of("Proveedor es obligatorio", "Tipo de orden es obligatorio"));
    }

    @Test
    void reglaDeNegocioDeFechasResponde400ConMensaje() throws Exception {
        String hoy = LocalDate.now().toString();
        String body = "{\"proveedor\":\"P\",\"fechaSolicitud\":\"" + hoy + "\",\"fechaRequerida\":\"2000-01-01\",\"tipo\":\"COMPRA\","
                + "\"partidasMaterial\":[{\"descripcion\":\"X\",\"cantidad\":2,\"unidad\":\"PZA\",\"precioUnitario\":10}]}";
        assertError(conToken("POST", "/api/ordenes", body), 400, "Bad Request",
                "Fecha requerida no puede ser anterior a fecha de solicitud", "/api/ordenes", List.of());
    }

    @Test
    void editarOrdenQueNoEstaEnBorradorResponde400ConMensajeDeEstado() throws Exception {
        String id = crearOrden();
        assertThat(conToken("PUT", "/api/ordenes/" + id + "/enviar", null).statusCode()).isEqualTo(200);
        assertError(conToken("PUT", "/api/ordenes/" + id, orden("\"Otro\"", "")), 400, "Bad Request",
                "Solo se pueden editar órdenes en estado BORRADOR", "/api/ordenes/" + id, List.of());
    }

    @Test
    void aprobarOrdenEnBorradorResponde400ConMensajeDeEstado() throws Exception {
        String id = crearOrden();
        assertError(conToken("PUT", "/api/ordenes/" + id + "/aprobar", null), 400, "Bad Request",
                "Solo se pueden aprobar órdenes en estado ENVIADA", "/api/ordenes/" + id + "/aprobar", List.of());
    }

    @Test
    void enviarOrdenInexistenteResponde400ConMensaje() throws Exception {
        assertError(conToken("PUT", "/api/ordenes/999999/enviar", null), 400, "Bad Request",
                "Orden no encontrada", "/api/ordenes/999999/enviar", List.of());
    }

    @Test
    void obtenerOrdenInexistenteResponde404() throws Exception {
        assertError(conToken("GET", "/api/ordenes/999999", null), 404, "Not Found",
                "Orden no encontrada", "/api/ordenes/999999", List.of());
    }

    @Test
    void loginFallidoRespondeMensajeGenericoParaUsuarioInexistentePasswordIncorrectoEInactivo() throws Exception {
        String inactivo = usuarioUnico();
        assertThat(send("POST", "/auth/register", "{\"usuario\":\"" + inactivo + "\",\"email\":\"" + inactivo
                + "@test.com\",\"password\":\"secreto123\"}", null).statusCode()).isEqualTo(201);
        User u = userRepository.findByUsuario(inactivo).orElseThrow();
        u.setActivo(false);
        userRepository.save(u);

        for (String credenciales : List.of(
                "{\"usuario\":\"" + usuarioUnico() + "\",\"password\":\"secreto123\"}",
                "{\"usuario\":\"danielcruz\",\"password\":\"mal\"}",
                "{\"usuario\":\"" + inactivo + "\",\"password\":\"secreto123\"}")) {
            assertError(send("POST", "/auth/login", credenciales, null), 401, "Unauthorized",
                    "Usuario o contraseña incorrectos", "/auth/login", List.of());
        }
    }

    @Test
    void registroDuplicadoResponde409() throws Exception {
        String usuario = usuarioUnico();
        String body = "{\"usuario\":\"" + usuario + "\",\"email\":\"" + usuario + "@test.com\",\"password\":\"secreto123\"}";
        assertThat(send("POST", "/auth/register", body, null).statusCode()).isEqualTo(201);
        assertError(send("POST", "/auth/register", body, null), 409, "Conflict",
                "El nombre de usuario ya existe", "/auth/register", List.of());
    }

    @Test
    void registroConRolInvalidoResponde400() throws Exception {
        String usuario = usuarioUnico();
        assertError(send("POST", "/auth/register", "{\"usuario\":\"" + usuario + "\",\"email\":\"" + usuario
                        + "@test.com\",\"password\":\"secreto123\",\"rol\":\"JEFE\"}", null), 400, "Bad Request",
                "Rol no válido. Valores permitidos: COMPRADOR, AUTORIZADOR", "/auth/register", List.of());
    }

    @Test
    void meSinCabeceraResponde400() throws Exception {
        assertError(send("GET", "/auth/me", null, null), 400, "Bad Request",
                "Falta la cabecera requerida 'Authorization'", "/auth/me", List.of());
    }

    @Test
    void meConTokenInvalidoResponde401() throws Exception {
        assertError(send("GET", "/auth/me", null, "Bearer no-es-un-jwt"), 401, "Unauthorized",
                "Token inválido o expirado", "/auth/me", List.of());
    }

    @Test
    void apiSinTokenResponde401ConFormatoEstandar() throws Exception {
        assertError(send("GET", "/api/ordenes", null, null), 401, "Unauthorized",
                "Se requiere autenticación: token ausente o inválido", "/api/ordenes", List.of());
    }

    @Test
    void apiConTokenInvalidoResponde401ConFormatoEstandar() throws Exception {
        assertError(send("GET", "/api/ordenes", null, "Bearer no-es-un-jwt"), 401, "Unauthorized",
                "Se requiere autenticación: token ausente o inválido", "/api/ordenes", List.of());
    }

    @Test
    void idConFormatoInvalidoResponde400() throws Exception {
        assertError(conToken("GET", "/api/ordenes/abc", null), 400, "Bad Request",
                "El parámetro 'id' tiene un formato inválido", "/api/ordenes/abc", List.of());
    }

    @Test
    void metodoNoSoportadoResponde405() throws Exception {
        assertError(conToken("DELETE", "/api/ordenes", null), 405, "Method Not Allowed",
                "El método DELETE no está permitido en esta ruta", "/api/ordenes", List.of());
    }

    @Test
    void jsonMalformadoResponde400() throws Exception {
        assertError(conToken("POST", "/api/ordenes", "{no es json"), 400, "Bad Request",
                "El cuerpo de la petición no es válido", "/api/ordenes", List.of());
    }

    @Test
    void idEnviadoPorElClienteAlCrearResponde500GenericoSinDetallesInternos() throws Exception {
        HttpResponse<String> r = conToken("POST", "/api/ordenes", orden("\"P\"", "\"id\":999999,"));
        assertError(r, 500, "Internal Server Error", "Error interno del servidor", "/api/ordenes", List.of());
        assertThat(r.body()).doesNotContainIgnoringCase("exception")
                .doesNotContainIgnoringCase("hibernate")
                .doesNotContainIgnoringCase("sql")
                .doesNotContain("org.", "trace");
    }

    @Test
    void peticionRechazadaPorElFirewallUsaElFormatoEstandarEnError() throws Exception {
        // Petición cruda: el firewall de Spring Security rechaza ";" y el contenedor despacha a /error
        try (java.net.Socket socket = new java.net.Socket("127.0.0.1", port)) {
            socket.getOutputStream().write(("GET /api/ordenes;x=1 HTTP/1.1\r\nHost: localhost\r\nAccept: application/json"
                    + "\r\nConnection: close\r\n\r\n").getBytes());
            String crudo = new String(socket.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertThat(crudo.split("\r\n", 2)[0]).contains(" 400");
            String cuerpo = crudo.substring(crudo.indexOf('{'), crudo.lastIndexOf('}') + 1);
            JsonNode body = json.readTree(cuerpo);
            assertThat(new ArrayList<>(body.propertyNames())).containsExactlyInAnyOrderElementsOf(CAMPOS);
            assertThat(body.path("status").asInt()).isEqualTo(400);
            assertThat(body.path("error").asString()).isEqualTo("Bad Request");
            assertThat(body.path("message").asString()).isEqualTo("La solicitud no es válida");
            assertThat(body.path("details").isArray()).isTrue();
            assertThat(cuerpo).doesNotContainIgnoringCase("exception").doesNotContain("trace");
        }
    }

    @Test
    void comportamientoPrevio_rutaDesconocidaSinTokenSigueRespondiendo401() throws Exception {
        assertError(send("GET", "/otro", null, null), 401, "Unauthorized",
                "Se requiere autenticación: token ausente o inválido", "/otro", List.of());
    }

    @Test
    void inexistenteEnPutDeleteCorregirResponde400Estandar() throws Exception {
        for (String[] c : new String[][]{{"PUT", "/api/ordenes/999999"}, {"DELETE", "/api/ordenes/999999"},
                {"PUT", "/api/ordenes/999999/corregir"}}) {
            assertError(conToken(c[0], c[1], c[0].equals("PUT") ? orden("\"P\"", "") : null),
                    400, "Bad Request", "Orden no encontrada", c[1], List.of());
        }
    }

    @Test
    void rechazarSinMotivoResponde400() throws Exception {
        String id = crearOrden();
        conToken("PUT", "/api/ordenes/" + id + "/enviar", null);
        assertError(conToken("PUT", "/api/ordenes/" + id + "/rechazar", "{\"motivo\":\"  \"}"), 400, "Bad Request",
                "Debe proporcionar un motivo para rechazar la orden", "/api/ordenes/" + id + "/rechazar", List.of());
    }

    @Test
    void tipoDeContenidoNoSoportadoResponde415() throws Exception {
        HttpRequest r = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/ordenes"))
                .header("Content-Type", "text/plain")
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString("hola")).build();
        assertError(http.send(r, HttpResponse.BodyHandlers.ofString()), 415, "Unsupported Media Type",
                "Tipo de contenido no soportado", "/api/ordenes", List.of());
    }

    @Test
    void idFueraDeRangoResponde400() throws Exception {
        assertError(conToken("GET", "/api/ordenes/99999999999999999999", null), 400, "Bad Request",
                "El parámetro 'id' tiene un formato inválido", "/api/ordenes/99999999999999999999", List.of());
    }
}
