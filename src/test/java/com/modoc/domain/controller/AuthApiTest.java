package com.modoc.domain.controller;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AuthApiTest {

    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();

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

    private static String usuarioUnico() {
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private HttpResponse<String> registrar(String usuario) throws Exception {
        return send("POST", "/auth/register",
                "{\"usuario\":\"" + usuario + "\",\"email\":\"" + usuario + "@test.com\",\"password\":\"secreto123\"}",
                null);
    }

    private HttpResponse<String> login(String usuario, String password) throws Exception {
        return send("POST", "/auth/login",
                "{\"usuario\":\"" + usuario + "\",\"password\":\"" + password + "\"}", null);
    }

    private static String token(HttpResponse<String> r) {
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(r.body());
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    @Test
    void registerResponde201SinPassword() throws Exception {
        String usuario = usuarioUnico();
        HttpResponse<String> r = registrar(usuario);
        assertThat(r.statusCode()).isEqualTo(201);
        assertThat(r.body()).contains("\"id\":", "\"usuario\":\"" + usuario + "\"",
                "\"email\":\"" + usuario + "@test.com\"", "\"rol\":\"COMPRADOR\"", "\"activo\":true");
        assertThat(r.body()).doesNotContain("password");
    }

    @Test
    void registerDuplicadoResponde409() throws Exception {
        String usuario = usuarioUnico();
        assertThat(registrar(usuario).statusCode()).isEqualTo(201);
        assertThat(registrar(usuario).statusCode()).isEqualTo(409);
    }

    @Test
    void meConTokenResponde200SinPassword() throws Exception {
        String usuario = usuarioUnico();
        registrar(usuario);
        HttpResponse<String> r = send("GET", "/auth/me", null, token(login(usuario, "secreto123")));
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).contains("\"usuario\":\"" + usuario + "\"", "\"rol\":\"COMPRADOR\"", "\"activo\":true");
        assertThat(r.body()).doesNotContain("password");
    }

    @Test
    void comportamientoPrevio_loginCorrectoResponde200ConToken() throws Exception {
        String usuario = usuarioUnico();
        registrar(usuario);
        HttpResponse<String> r = login(usuario, "secreto123");
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(token(r)).isNotBlank();
    }

    @Test
    void comportamientoPrevio_loginConPasswordIncorrectoResponde401() throws Exception {
        String usuario = usuarioUnico();
        registrar(usuario);
        assertThat(login(usuario, "incorrecta").statusCode()).isEqualTo(401);
    }

    @Test
    void comportamientoPrevio_loginUsuarioInexistenteResponde401() throws Exception {
        assertThat(login(usuarioUnico(), "secreto123").statusCode()).isEqualTo(401);
    }
}
