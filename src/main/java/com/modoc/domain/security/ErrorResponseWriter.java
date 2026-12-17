package com.modoc.domain.security;

import com.modoc.domain.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Escribe un ErrorResponse directamente en la respuesta: lo usan los manejadores de Spring Security,
 * que actúan antes de llegar a los controladores (y a GlobalExceptionHandler).
 */
final class ErrorResponseWriter {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ErrorResponseWriter() {
    }

    static void escribir(HttpServletRequest request, HttpServletResponse response, HttpStatus status)
            throws IOException {
        if (response.isCommitted()) {
            return;
        }
        ErrorResponse body = ErrorResponse.of(status, ErrorResponse.mensajePorDefecto(status.value()),
                request.getRequestURI());
        response.setStatus(status.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(JSON.writeValueAsString(body));
        response.getWriter().flush();
    }
}
