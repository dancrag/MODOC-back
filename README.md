# MODOC Backend

API REST (Spring Boot 4, Java 21) del módulo de **Órdenes de Compra y Servicio**.
Para ejecutar con Docker/MySQL consulta [DOCKER.md](DOCKER.md).

## Documentación de la API (Swagger)

La documentación OpenAPI se genera automáticamente (springdoc) y es pública (no requiere token) tanto en local como en Docker:

| Recurso | URL |
|---------|-----|
| Swagger UI | http://localhost:8080/swagger-ui.html |
| OpenAPI (JSON) | http://localhost:8080/v3/api-docs |

> Si cambiaste el puerto del backend en Docker (`MODOC_BACKEND_PORT`), usa ese puerto en lugar de `8080`.

### Probar endpoints protegidos con "Authorize"

Las rutas `/api/**` y `GET /auth/me` requieren un token JWT. Sin token, `/api/**` responde `401` y `GET /auth/me` responde `400` (falta la cabecera `Authorization`); con un token inválido, ambas responden `401`.

1. En Swagger UI abre **Autenticación → POST /auth/login** y ejecútalo con tus credenciales:
   ```json
   { "usuario": "danielcruz", "password": "secreto123" }
   ```
2. Copia el valor de `token` de la respuesta.
3. Pulsa **Authorize** (candado), pega el token **sin** el prefijo `Bearer` y confirma.
4. Ya puedes ejecutar los endpoints de **Órdenes**; el token se conserva al recargar la página.

Flujo de estatus de una orden: `BORRADOR → ENVIADA → (APROBADA | RECHAZADA → BORRADOR)`.
