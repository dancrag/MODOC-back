package com.modoc.domain.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Metadatos de la documentación OpenAPI (Swagger UI en /swagger-ui.html, JSON en /v3/api-docs)
 * y esquema de seguridad JWT para el botón "Authorize".
 */
@Configuration
public class OpenApiConfig {

    /** Nombre del esquema de seguridad referenciado por @SecurityRequirement(name = "bearerAuth"). */
    public static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI modocOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("MODOC API")
                        .version("0.0.1")
                        .description("""
                                API del módulo de **Órdenes de Compra y Servicio** de MODOC.

                                Flujo de estatus de una orden:
                                `BORRADOR → ENVIADA → (APROBADA | RECHAZADA → BORRADOR)`

                                - Solo las órdenes en `BORRADOR` se pueden editar o eliminar.
                                - Una orden `RECHAZADA` se corrige y vuelve a `BORRADOR`.
                                - `APROBADA` es el estado final.

                                Autenticación: obtén un token con `POST /auth/login` y pégalo en
                                **Authorize** (sin el prefijo `Bearer`). Todas las rutas `/api/**`
                                requieren el token y responden 401 sin él.
                                """))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Token JWT obtenido en POST /auth/login")));
    }
}
