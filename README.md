# MODOC Backend

API REST (Spring Boot 4, Java 21) del módulo de **Órdenes de Compra y Servicio**.
Para ejecutar con Docker/MySQL consulta [DOCKER.md](DOCKER.md).

## Colección Postman

Importa [MODOC.postman_collection.json](postman/MODOC.postman_collection.json).
En las variables de la colección configura `baseUrl`, `usuario` y `password`;
no compartas ni exportes credenciales o tokens. Ejecuta **Login** para guardar
el token y **Crear orden** para guardar `ordenId`, o asigna el ID manualmente.

Usa una base de pruebas: las peticiones de creación, edición, cambio de estado y
eliminación modifican datos. Los flujos de aprobación y rechazo son alternativos,
por lo que no debe ejecutarse toda la colección en secuencia sin revisar los
estados. La descarga PDF requiere una orden aprobada; utiliza **Send and Download**.
Para verificar la colección localmente, ejecuta `node postman/test-coleccion.cjs`.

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

### Listado paginado y filtros (`GET /api/ordenes`)

`GET /api/ordenes?page=0&size=10&proveedor=acme&estatus=ENVIADA&tipo=COMPRA` — todos los parámetros son opcionales y combinables. El paginado y los filtros se resuelven en la consulta a la base de datos.

| Parámetro | Descripción |
|-----------|-------------|
| `page` | Página, empieza en `0` (por defecto `0`). Negativo → `400`. |
| `size` | Tamaño de página (por defecto `10`, máximo `100`: los valores mayores se limitan a `100`). Menor que `1` → `400`. |
| `proveedor` | Coincidencia parcial sin distinguir mayúsculas; se recortan espacios y en blanco no filtra. |
| `estatus` | Exacto: `BORRADOR`, `ENVIADA`, `RECHAZADA`, `APROBADA` (en blanco no filtra; otro valor → `400`). |
| `tipo` | Exacto: `COMPRA`, `SERVICIO`, `MIXTA` (en blanco no filtra; otro valor → `400`). |

Orden: más recientes primero (`fechaSolicitud` descendente y, a igual fecha, `id` descendente). Respuesta `200`:

```json
{ "content": [ { "id": 1, "folio": "OC-2025-0001", "partidasMaterial": [], "partidasHoras": [] } ],
  "page": 0, "size": 10, "totalElements": 37, "totalPages": 4 }
```

`size` refleja el tamaño aplicado (p. ej. `100` si se pidió `500`); sin resultados, `content` es `[]` y `totalElements`/`totalPages` son `0`. Los errores usan el formato estándar (p. ej. `Estatus no válido. Valores permitidos: BORRADOR, ENVIADA, RECHAZADA, APROBADA`).

### Datos de aprobación

Al aprobar (`PUT /api/ordenes/{id}/aprobar`) se guardan `fechaAprobacion` (instante ISO-8601 en UTC, p. ej. `"2025-01-16T18:45:12.345Z"`) y `usuarioAprobacion` (usuario del token). Ambos campos de `OrdenDTO` son de solo lectura y valen `null` si la orden no está aprobada o se aprobó antes de registrar estos datos (columnas opcionales `fecha_aprobacion` y `usuario_aprobacion`, agregadas por `ddl-auto=update` sin rellenar datos previos).

### Exportar orden a PDF (`GET /api/ordenes/{id}/pdf`)

Solo para órdenes `APROBADA`. Responde `200` con `Content-Type: application/pdf` y `Content-Disposition: attachment; filename="OC-AAAA-NNNN.pdf"` (expuesta por CORS para que el frontend lea el nombre). El PDF (OpenPDF) incluye folio, estatus, proveedor, tipo, fechas, observaciones (`—` si no hay), los datos de aprobación (`Aprobada por: <usuario> el dd/MM/yyyy HH:mm`, hora de America/Mexico_City, o `Aprobación: sin registro`), las tablas de partidas de material y de horas (`Sin partidas` si están vacías) y subtotal, IVA (16%) y total con formato `$1,234.56`.

Errores (formato estándar en JSON aunque se envíe `Accept: application/pdf`): orden no aprobada → `409` (`Solo se pueden exportar órdenes APROBADAS`); inexistente → `404` (`Orden no encontrada`); sin token → `401`; id no numérico → `400`.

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
