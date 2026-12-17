package com.modoc.domain.config;

import com.modoc.domain.dto.ErrorResponse;
import org.springframework.boot.web.error.ErrorAttributeOptions;
import org.springframework.boot.webmvc.error.DefaultErrorAttributes;
import org.springframework.boot.webmvc.error.ErrorAttributes;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.context.request.WebRequest;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Errores que no pasan por GlobalExceptionHandler y terminan en /error (p. ej. rechazos del firewall,
 * errores en filtros o sendError del contenedor): el JSON de /error usa también el formato estándar
 * ErrorResponse, con un mensaje genérico según el código y sin trazas ni mensajes internos.
 */
@Configuration
public class ErrorFormatoConfig {

    @Bean
    public ErrorAttributes errorAttributes() {
        return new DefaultErrorAttributes() {
            @Override
            public Map<String, Object> getErrorAttributes(WebRequest webRequest, ErrorAttributeOptions options) {
                Map<String, Object> base = super.getErrorAttributes(webRequest,
                        ErrorAttributeOptions.of(ErrorAttributeOptions.Include.PATH, ErrorAttributeOptions.Include.STATUS,
                                ErrorAttributeOptions.Include.ERROR));
                int status = base.get("status") instanceof Integer s ? s : HttpStatus.INTERNAL_SERVER_ERROR.value();
                HttpStatus resuelto = HttpStatus.resolve(status);
                if (resuelto == null) {
                    resuelto = HttpStatus.INTERNAL_SERVER_ERROR;
                }
                Object path = base.get("path");
                ErrorResponse error = ErrorResponse.of(resuelto, ErrorResponse.mensajePorDefecto(resuelto.value()),
                        path != null ? path.toString() : "", List.of());
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("timestamp", error.timestamp());
                body.put("status", error.status());
                body.put("error", error.error());
                body.put("message", error.message());
                body.put("path", error.path());
                body.put("details", error.details());
                return body;
            }
        };
    }
}
