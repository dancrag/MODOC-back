package com.modoc.domain.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Ninguna ruta produce hoy un 403 (no hay reglas por rol), así que el AccessDeniedHandler se prueba
 * directamente: debe escribir el formato estándar de S19.
 */
class ManejadoresSeguridadTest {

    private final JsonMapper json = JsonMapper.builder().build();

    private JsonNode assertEstandar(MockHttpServletResponse r, int status, String error, String message,
                                    String path) throws Exception {
        assertThat(r.getStatus()).isEqualTo(status);
        assertThat(r.getContentType()).contains("application/json");
        JsonNode body = json.readTree(r.getContentAsString());
        assertThat(new ArrayList<>(body.propertyNames()))
                .containsExactlyInAnyOrder("timestamp", "status", "error", "message", "path", "details");
        assertThat(Instant.parse(body.path("timestamp").asString())).isNotNull();
        assertThat(body.path("status").asInt()).isEqualTo(status);
        assertThat(body.path("error").asString()).isEqualTo(error);
        assertThat(body.path("message").asString()).isEqualTo(message);
        assertThat(body.path("path").asString()).isEqualTo(path);
        assertThat(body.path("details").isArray()).isTrue();
        assertThat(body.path("details").size()).isZero();
        return body;
    }

    @Test
    void accesoDenegadoResponde403ConFormatoEstandar() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/ordenes");
        MockHttpServletResponse res = new MockHttpServletResponse();
        new RestAccessDeniedHandler().handle(req, res, new AccessDeniedException("interno"));
        assertEstandar(res, 403, "Forbidden", "No tiene permisos para acceder a este recurso", "/api/ordenes");
        assertThat(res.getContentAsString()).doesNotContain("interno");
    }

    @Test
    void sinAutenticacionResponde401ConFormatoEstandarSinMensajeInterno() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/ordenes/1");
        MockHttpServletResponse res = new MockHttpServletResponse();
        new RestAuthenticationEntryPoint().commence(req, res, new BadCredentialsException("interno"));
        assertEstandar(res, 401, "Unauthorized", "Se requiere autenticación: token ausente o inválido", "/api/ordenes/1");
        assertThat(res.getContentAsString()).doesNotContain("interno");
    }
}
