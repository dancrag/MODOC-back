# MODOC Backend - Docker & Cloud Run

Este repositorio (MODOC-back) construye su propia imagen: el contexto de build es la raíz del repositorio.

En Docker la base de datos es **MySQL 8.4** (contenedor `mysql`). Fuera de Docker el backend sigue usando **H2 en archivo** por defecto (ver [Persistencia de datos](#persistencia-de-datos)).

## 🐳 Ejecución Local con Docker

### Requisitos
- Docker 20.10+
- Docker Compose 2.0+

### Contenedores

`docker-compose.yml` define 3 servicios:

| Servicio   | Imagen / build                         | Puerto (host)                     |
|------------|----------------------------------------|-----------------------------------|
| `mysql`    | `mysql:8.4`, datos en el volumen `modoc-mysql-data` | `${MODOC_MYSQL_PORT:-3306}`  |
| `backend`  | `Dockerfile` de este repositorio       | `${MODOC_BACKEND_PORT:-8080}`     |
| `frontend` | [MODOC-front](https://github.com/dancrag/MODOC-front) desde Git | `${MODOC_FRONTEND_PORT:-3000}` |

El backend espera a que MySQL esté *healthy* (`mysqladmin ping`) antes de arrancar y crea/actualiza las tablas con Hibernate (`ddl-auto=update`).

### Configuración: archivo `.env`

Las credenciales de MySQL se leen de un archivo `.env` junto a `docker-compose.yml`. Ese archivo **no se versiona** (está en `.gitignore`); el repositorio incluye la plantilla `env.example`:

```bash
cp env.example .env
# edita .env y cambia MYSQL_PASSWORD y MYSQL_ROOT_PASSWORD
```

| Variable              | Uso                                                | Por defecto |
|-----------------------|----------------------------------------------------|-------------|
| `MYSQL_DATABASE`      | Base que crea MySQL y que usa el backend           | `modoc`     |
| `MYSQL_USER`          | Usuario de la aplicación                           | `modoc`     |
| `MYSQL_PASSWORD`      | Contraseña del usuario de la aplicación            | **obligatoria** |
| `MYSQL_ROOT_PASSWORD` | Contraseña de `root` de MySQL                      | **obligatoria** |
| `MODOC_MYSQL_PORT`    | Puerto publicado de MySQL en el host               | `3306`      |
| `MODOC_BACKEND_PORT`  | Puerto publicado del backend                       | `8080`      |
| `MODOC_FRONTEND_PORT` | Puerto publicado del frontend                      | `3000`      |
| `MODOC_FRONT_REF`     | Rama o tag de MODOC-front a construir              | `dev`       |

Si falta `.env` (o una de las contraseñas), `docker compose` se detiene con un mensaje como `required variable MYSQL_PASSWORD is missing a value: Define MYSQL_PASSWORD en .env (copia env.example a .env)`.

> MySQL solo aplica `MYSQL_DATABASE`, `MYSQL_USER` y las contraseñas la primera vez, cuando el volumen está vacío. Para cambiarlas después hay que hacerlo dentro de MySQL (o borrar el volumen con `docker compose down -v`, perdiendo los datos).

### Solo base de datos + backend

```bash
# Desde la raíz del repositorio
docker compose up --build mysql backend

# En background
docker compose up -d --build mysql backend

# Ver logs
docker compose logs -f backend

# Detener
docker compose down
```

Sin Compose (con un MySQL accesible desde el contenedor):

```bash
docker build -t modoc-backend .
docker run -p 8080:8080 \
  -e SPRING_DATASOURCE_URL=jdbc:mysql://HOST_MYSQL:3306/modoc \
  -e SPRING_DATASOURCE_USERNAME=modoc \
  -e SPRING_DATASOURCE_PASSWORD=tu-contrasena \
  -e SPRING_H2_CONSOLE_ENABLED=false \
  modoc-backend
```

### Stack completo (mysql + backend + frontend)

El servicio `frontend` se construye directamente desde Git ([MODOC-front](https://github.com/dancrag/MODOC-front)), así que no hace falta clonar el frontend.

```bash
# Usa la rama dev del frontend
docker compose up --build

# Otra rama o tag del frontend
MODOC_FRONT_REF=feat/mi-rama docker compose up --build
```

- `MODOC_FRONT_REF` (por defecto `dev`) indica la rama o tag de MODOC-front a construir.
- El frontend necesita el `Dockerfile` con rutas relativas a la raíz de su repositorio. Mientras ese cambio no esté mergeado en `dev`, apuntá a la rama que lo contiene, por ejemplo `MODOC_FRONT_REF=feat/persistencia-datos-front`.

### Puertos
- Los puertos publicados por defecto son `3306` (MySQL), `8080` (backend) y `3000` (frontend). Se pueden cambiar con `MODOC_MYSQL_PORT`, `MODOC_BACKEND_PORT` y `MODOC_FRONTEND_PORT`.
- El frontend llama al backend desde el navegador en `http://localhost:8080`: para usar la aplicación completa, el backend tiene que quedar publicado en el puerto `8080`.

### Acceso
- **Frontend**: http://localhost:3000
- **Backend API**: http://localhost:8080/api
- **Auth**: http://localhost:8080/auth
- **MySQL**: `localhost:${MODOC_MYSQL_PORT:-3306}`, base `MYSQL_DATABASE`, usuario `MYSQL_USER`
- La consola H2 (`/h2-console`) está desactivada en Docker (`SPRING_H2_CONSOLE_ENABLED=false`): solo tiene sentido con H2.

### Conectarse a MySQL

```bash
# Cliente dentro del contenedor (pide MYSQL_PASSWORD)
docker compose exec mysql mysql --default-character-set=utf8mb4 -u modoc -p modoc

# Desde el host con cualquier cliente (DBeaver, MySQL Workbench, mysql CLI...)
mysql -h 127.0.0.1 -P 3306 -u modoc -p modoc
```

Usa `--default-character-set=utf8mb4` en el cliente `mysql` para ver bien acentos y `ñ` (los datos se guardan en `utf8mb4`).

Tablas: `usuarios`, `ordenes`, `partidas_material`, `partidas_horas`.

### Persistencia de datos
- **Docker (MySQL)**: los datos viven en el volumen `modoc-mysql-data` (`/var/lib/mysql`). `docker compose restart`, `docker compose down` y `up` conservan los datos; `docker compose down -v` borra el volumen y deja la base vacía.
- **Local sin Docker (H2, por defecto)**: `./mvnw spring-boot:run` usa H2 en archivo `./data/modoc`, relativo al directorio desde donde arrancás el backend (desde la raíz del repositorio queda en `data/modoc.mv.db`, ignorado por git y por Docker). Para usar otra ubicación, definí `MODOC_DB_URL`, por ejemplo `MODOC_DB_URL=jdbc:h2:file:/ruta/modoc`.
- **Local sin Docker contra MySQL**: definí las variables de Spring; el driver y el dialecto se detectan desde la URL:
  ```bash
  docker compose up -d mysql
  SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3306/modoc \
  SPRING_DATASOURCE_USERNAME=modoc \
  SPRING_DATASOURCE_PASSWORD=tu-contrasena \
  SPRING_H2_CONSOLE_ENABLED=false \
  ./mvnw spring-boot:run
  ```
- **Tests**: el perfil `test` usa una base H2 en memoria aislada, así que no tocan tus datos.

---

## 🔁 Migrar datos de H2 a MySQL

Antes de este cambio el compose guardaba los datos en H2, en el volumen `<proyecto>_modoc-data` (por ejemplo `domain_modoc-data` si lo levantabas desde esta carpeta, o `modoc_modoc-data` con el compose del monorepo). El compose ya no declara ese volumen, así que `docker compose down -v` no lo borra: queda como origen de la migración y como respaldo.

El script [`scripts/migrar-h2-a-mysql.sh`](scripts/migrar-h2-a-mysql.sh) copia `usuarios`, `ordenes`, `partidas_material` y `partidas_horas` conservando ids, hashes de contraseña (bcrypt), folios, fechas, estatus, totales y textos con acentos o saltos de línea. Los usuarios migrados inician sesión con su contraseña de siempre.

**Cómo funciona**: lanza un contenedor temporal `eclipse-temurin:21-jdk-alpine` (la misma imagen base del build) que ejecuta un pequeño programa Java JDBC → JDBC con los drivers H2 y MySQL incluidos en el `app.jar` del backend (misma versión de H2 que escribió el archivo). Todo se inserta en una sola transacción; al final compara fila por fila H2 y MySQL y ajusta `AUTO_INCREMENT` para que los ids y folios nuevos continúen después de los migrados.

**Seguridad**:
- El origen H2 se monta siempre en **solo lectura** (`:ro`) y se abre en modo lectura; nunca se modifica.
- Se niega a usar un volumen H2 que esté montado en un contenedor en marcha (detén antes el backend H2).
- Se niega a ejecutarse si el backend del compose está en marcha.
- Se niega si MySQL ya tiene órdenes o partidas, o usuarios distintos de los 2 que crea el seeder (`danielcruz1im18@gmail.com`, `autorizador@modoc.com`). Solo esos usuarios sembrados se borran, para insertar los originales con sus ids.

### Paso a paso

```bash
# Desde la raíz del repositorio (MODOC-back)

# 1. Configura MySQL (docker compose necesita .env) y detén el backend antiguo (H2)
#    para que el archivo quede cerrado y consistente
cp env.example .env                  # y edita las contraseñas
docker compose stop backend          # o: docker stop <contenedor-backend-h2>

# 2. (Recomendado) respaldo del archivo H2, leyendo el volumen en solo lectura
mkdir -p "$HOME/modoc-respaldo-h2"
docker run --rm -v domain_modoc-data:/src:ro -v "$HOME/modoc-respaldo-h2":/dst alpine cp /src/modoc.mv.db /dst/

# 3. Arranca mysql + backend una vez: Hibernate crea las tablas y el seeder
#    los 2 usuarios por defecto
docker compose up -d --build mysql backend
docker compose logs -f backend       # espera "Started DomainApplication" y sal con Ctrl+C

# 4. Detén el backend (mysql sigue en marcha) y migra
docker compose stop backend
./scripts/migrar-h2-a-mysql.sh --h2-volume domain_modoc-data
#   o desde la copia:  ./scripts/migrar-h2-a-mysql.sh --h2-file "$HOME/modoc-respaldo-h2/modoc.mv.db"

# 5. Arranca todo y verifica
docker compose up -d
```

El script termina mostrando el número de filas por tabla en H2 y MySQL y si el contenido es idéntico. Comprueba además en la aplicación que puedes iniciar sesión con un usuario migrado, que el listado de órdenes muestra los mismos folios y totales, y que una orden nueva recibe el siguiente folio.

Opciones útiles: `--project NOMBRE` si el compose usa un nombre de proyecto distinto (`-p`), `--compose-file RUTA` para otro `docker-compose.yml`, `--h2-name NOMBRE` si el archivo del volumen no se llama `modoc.mv.db`. Ayuda completa: `./scripts/migrar-h2-a-mysql.sh --help`.

Cuando hayas comprobado los datos en MySQL, puedes borrar el volumen H2 antiguo (`docker volume rm domain_modoc-data`); hasta entonces sirve de respaldo.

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
  --allow-unauthenticated \
  --set-env-vars SPRING_DATASOURCE_URL=jdbc:mysql://IP_PRIVADA_CLOUD_SQL:3306/modoc,SPRING_DATASOURCE_USERNAME=modoc,SPRING_H2_CONSOLE_ENABLED=false \
  --set-secrets SPRING_DATASOURCE_PASSWORD=modoc-db-password:latest
```

> ⚠️ **Base de datos en Cloud Run**: los contenedores de Cloud Run son efímeros y no hay contenedor `mysql`; sin configuración el backend usaría H2 en archivo, que se pierde en cada redeploy. En producción usa **Cloud SQL para MySQL** (8.4) y configura `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` y `SPRING_DATASOURCE_PASSWORD` (mejor desde Secret Manager), por ejemplo con IP privada vía conector de VPC o con el Cloud SQL Auth Proxy. Los datos se pueden pasar desde el MySQL de Docker con `mysqldump`.

---

## 🔐 Variables de Entorno

```
SPRING_DATASOURCE_URL          # p. ej. jdbc:mysql://mysql:3306/modoc (Docker la define desde .env)
SPRING_DATASOURCE_USERNAME
SPRING_DATASOURCE_PASSWORD
SPRING_H2_CONSOLE_ENABLED      # false con MySQL
JWT_SECRET
JWT_EXPIRATION
MODOC_DB_URL                   # solo ejecución local sin Docker con H2 (por defecto jdbc:h2:file:./data/modoc)
MYSQL_DATABASE, MYSQL_USER, MYSQL_PASSWORD, MYSQL_ROOT_PASSWORD   # docker compose (.env)
MODOC_MYSQL_PORT               # docker compose: puerto publicado de MySQL (por defecto 3306)
MODOC_FRONT_REF                # docker compose: rama/tag de MODOC-front (por defecto dev)
MODOC_BACKEND_PORT             # docker compose: puerto publicado del backend (por defecto 8080)
MODOC_FRONTEND_PORT            # docker compose: puerto publicado del frontend (por defecto 3000)
```

---

## ✅ Health Checks

- MySQL: `docker compose ps` muestra `healthy` (healthcheck `mysqladmin ping`).
- Backend: `curl -s -o /dev/null -w '%{http_code}' http://localhost:8080/api/ordenes` responde `401` (en marcha, requiere token).
- Frontend: `GET http://localhost:3000/health`
