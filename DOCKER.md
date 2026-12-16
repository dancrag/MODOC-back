# MODOC Backend - Docker & Cloud Run

Este repositorio (MODOC-back) construye su propia imagen: el contexto de build es la raíz del repositorio.

## 🐳 Ejecución Local con Docker

### Requisitos
- Docker 20.10+
- Docker Compose 2.0+

### Solo el backend

```bash
# Desde la raíz del repositorio
docker compose up --build backend

# En background
docker compose up -d --build backend

# Ver logs
docker compose logs -f backend

# Detener
docker compose down
```

Sin Compose:

```bash
docker build -t modoc-backend .
docker run -p 8080:8080 -v modoc-data:/app/data \
  -e SPRING_DATASOURCE_URL=jdbc:h2:file:/app/data/modoc \
  -e SPRING_JPA_HIBERNATE_DDL_AUTO=update \
  modoc-backend
```

### Stack completo (frontend + backend)

El `docker-compose.yml` de este repositorio también define el servicio `frontend`, que se construye directamente desde Git ([MODOC-front](https://github.com/dancrag/MODOC-front)), así que no hace falta clonar el frontend.

```bash
# Usa la rama dev del frontend
docker compose up --build

# Otra rama o tag del frontend
MODOC_FRONT_REF=feat/mi-rama docker compose up --build
```

- `MODOC_FRONT_REF` (por defecto `dev`) indica la rama o tag de MODOC-front a construir.
- El frontend necesita el `Dockerfile` con rutas relativas a la raíz de su repositorio. Mientras ese cambio no esté mergeado en `dev`, apuntá a la rama que lo contiene, por ejemplo `MODOC_FRONT_REF=feat/persistencia-datos-front`.

### Puertos
- Los puertos publicados por defecto son `8080` (backend) y `3000` (frontend). Se pueden cambiar con `MODOC_BACKEND_PORT` y `MODOC_FRONTEND_PORT`.
- El frontend llama al backend desde el navegador en `http://localhost:8080`: para usar la aplicación completa, el backend tiene que quedar publicado en el puerto `8080`.

### Acceso
- **Frontend**: http://localhost:3000
- **Backend API**: http://localhost:8080/api
- **Auth**: http://localhost:8080/auth
- **H2 Console**: http://localhost:8080/h2-console (JDBC URL: `jdbc:h2:file:/app/data/modoc`, usuario `sa`, sin contraseña)

### Persistencia de datos
Los usuarios y las órdenes de compra se guardan en una base H2 en archivo, así que siguen ahí después de reiniciar las aplicaciones.

- **Docker**: el archivo vive en el volumen `modoc-data` (`/app/data` dentro del contenedor). `docker compose restart`, `docker compose down` y `up` conservan los datos; `docker compose down -v` borra el volumen y deja la base vacía.
- **Local (sin Docker)**: la ruta por defecto `./data/modoc` es relativa al directorio desde donde arrancás el backend. Desde la raíz del repositorio (`./mvnw spring-boot:run`) queda en `data/modoc.mv.db` (ignorado por git y por Docker). Para usar otra ubicación, definí `MODOC_DB_URL`, por ejemplo `MODOC_DB_URL=jdbc:h2:file:/ruta/modoc`.
- **Tests**: el perfil `test` usa una base en memoria aislada, así que no tocan tus datos.

---

## ☁️ Despliegue en Cloud Run

```bash
gcloud auth login
gcloud config set project YOUR_PROJECT_ID

# Desde la raíz del repositorio
docker build -t gcr.io/YOUR_PROJECT_ID/modoc-backend:latest .
docker push gcr.io/YOUR_PROJECT_ID/modoc-backend:latest

gcloud run deploy modoc-backend \
  --image gcr.io/YOUR_PROJECT_ID/modoc-backend:latest \
  --platform managed \
  --region us-central1 \
  --port 8080 \
  --memory 1Gi \
  --allow-unauthenticated
```

> ⚠️ **Persistencia en Cloud Run**: los contenedores de Cloud Run son efímeros. Una base H2 en archivo se pierde en cada redeploy y cada instancia nueva arranca con su propia base vacía. Para producción hace falta una base gestionada (por ejemplo Cloud SQL con PostgreSQL), configurada con `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` y `SPRING_DATASOURCE_PASSWORD`.

---

## 🔐 Variables de Entorno (opcional)

```
SPRING_DATASOURCE_URL
SPRING_DATASOURCE_USERNAME
SPRING_DATASOURCE_PASSWORD
JWT_SECRET
JWT_EXPIRATION
MODOC_DB_URL          # solo ejecución local sin Docker
MODOC_FRONT_REF       # docker compose: rama/tag de MODOC-front (por defecto dev)
MODOC_BACKEND_PORT    # docker compose: puerto publicado del backend (por defecto 8080)
MODOC_FRONTEND_PORT   # docker compose: puerto publicado del frontend (por defecto 3000)
```

---

## ✅ Health Checks

- Backend: `GET http://localhost:8080/h2-console`
- Frontend: `GET http://localhost:3000/health`
