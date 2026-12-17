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

### Formato de errores

Todas las respuestas de error (400, 401, 403, 404, 405, 409, 500…), incluidas las de seguridad, usan el mismo cuerpo JSON (`Content-Type: application/json`), documentado en Swagger como esquema `ErrorResponse`:

```json
{
  "timestamp": "2025-01-15T10:30:00.123Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Los datos enviados no son válidos",
  "path": "/api/ordenes",
  "details": ["Proveedor es obligatorio", "Tipo de orden es obligatorio"]
}
```

- `timestamp`: instante ISO-8601 (UTC); `error`: frase del código HTTP; `path`: ruta de la petición.
- `message`: mensaje en español (p. ej. `Solo se pueden editar órdenes en estado BORRADOR`, `Orden no encontrada`).
- `details`: mensajes de validación por campo, ordenados; `[]` si no aplica.
- El login fallido responde siempre `401` con `Usuario o contraseña incorrectos` (no revela si el usuario existe).
- Los errores inesperados responden `500` con `Error interno del servidor`, sin trazas ni detalles internos.
