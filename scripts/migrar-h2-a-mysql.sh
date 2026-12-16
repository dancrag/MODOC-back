#!/usr/bin/env bash
# Migra los datos de MODOC desde una base H2 (archivo) a la base MySQL del compose.
#
# Copia, en este orden y conservando los ids: usuarios (con sus hashes bcrypt),
# ordenes (folios, fechas, estatus, totales, observaciones, motivo de rechazo),
# partidas_material y partidas_horas. Todo dentro de una única transacción en MySQL;
# al terminar compara fila por fila origen y destino.
#
# Cómo funciona: un contenedor temporal con JDK (la misma imagen base que el build
# del backend) ejecuta un pequeño programa Java JDBC -> JDBC. Usa el driver H2 y el
# driver MySQL incluidos en el app.jar de la imagen del backend, así que el formato
# del archivo H2 coincide con el de la versión que lo escribió. El origen H2 se
# monta SIEMPRE en solo lectura (:ro) y se abre con ACCESS_MODE_DATA=r.
#
# Requisitos previos (ver DOCKER.md):
#   1. El esquema de MySQL ya existe: el backend arrancó una vez contra MySQL
#      (Hibernate crea las tablas y el seeder los 2 usuarios por defecto).
#   2. El backend del compose está DETENIDO (docker compose stop backend) y el
#      servicio mysql está en marcha y "healthy".
#   3. MySQL no tiene órdenes ni partidas, y solo contiene los usuarios sembrados
#      por defecto (que se borran para insertar los originales con sus ids).
#   4. Ningún contenedor en marcha usa el origen H2 (detén el backend H2 antiguo).
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

H2_FILE=""
H2_VOLUME=""
H2_NAME="modoc"
COMPOSE_FILE="${SCRIPT_DIR}/../docker-compose.yml"
PROJECT=""
MYSQL_SERVICE="mysql"
BACKEND_SERVICE="backend"
JDK_IMAGE="${MODOC_MIGRACION_JDK_IMAGE:-eclipse-temurin:21-jdk-alpine}"

usage() {
  cat <<'EOF'
Uso:
  migrar-h2-a-mysql.sh (--h2-file RUTA/modoc.mv.db | --h2-volume VOLUMEN) [opciones]

Origen H2 (uno de los dos, siempre se monta en solo lectura):
  --h2-file RUTA        Copia del archivo H2 (p. ej. /tmp/modoc-h2/modoc.mv.db)
  --h2-volume VOLUMEN   Volumen Docker con el archivo H2 (p. ej. modoc_modoc-data);
                        ningún contenedor en marcha puede estar usándolo
  --h2-name NOMBRE      Nombre de la base dentro del volumen (por defecto: modoc,
                        es decir modoc.mv.db)

Destino (stack de docker compose):
  --compose-file ARCHIVO   docker-compose.yml del stack (por defecto: el de domain/)
  --project NOMBRE         Nombre del proyecto compose (-p), si no es el por defecto
  --mysql-service NOMBRE   Servicio MySQL (por defecto: mysql)
  --backend-service NOMBRE Servicio backend (por defecto: backend)

  -h, --help               Muestra esta ayuda
EOF
}

die() {
  echo "ERROR: $*" >&2
  exit 1
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --h2-file) H2_FILE="${2:-}"; shift 2 ;;
    --h2-volume) H2_VOLUME="${2:-}"; shift 2 ;;
    --h2-name) H2_NAME="${2:-}"; shift 2 ;;
    --compose-file) COMPOSE_FILE="${2:-}"; shift 2 ;;
    --project) PROJECT="${2:-}"; shift 2 ;;
    --mysql-service) MYSQL_SERVICE="${2:-}"; shift 2 ;;
    --backend-service) BACKEND_SERVICE="${2:-}"; shift 2 ;;
    -h|--help) usage; exit 0 ;;
    *) usage >&2; die "opción desconocida: $1" ;;
  esac
done

command -v docker >/dev/null 2>&1 || die "no se encontró el comando docker"

if [[ -n "$H2_FILE" && -n "$H2_VOLUME" ]] || [[ -z "$H2_FILE" && -z "$H2_VOLUME" ]]; then
  usage >&2
  die "indica exactamente un origen: --h2-file o --h2-volume"
fi
[[ -f "$COMPOSE_FILE" ]] || die "no existe el archivo compose: $COMPOSE_FILE"

compose() {
  docker compose -f "$COMPOSE_FILE" ${PROJECT:+-p "$PROJECT"} "$@"
}

# --- Origen H2 (solo lectura) ------------------------------------------------
if [[ -n "$H2_FILE" ]]; then
  [[ -f "$H2_FILE" ]] || die "no existe el archivo H2: $H2_FILE"
  case "$H2_FILE" in
    *.mv.db) ;;
    *) die "el archivo H2 debe terminar en .mv.db: $H2_FILE" ;;
  esac
  H2_DIR="$(cd "$(dirname "$H2_FILE")" && pwd)"
  H2_NAME="$(basename "$H2_FILE" .mv.db)"
  H2_MOUNT="${H2_DIR}:/h2src:ro"
  echo "Origen H2: archivo ${H2_DIR}/${H2_NAME}.mv.db (montado en solo lectura)"
else
  docker volume inspect "$H2_VOLUME" >/dev/null 2>&1 || die "no existe el volumen Docker: $H2_VOLUME"
  en_uso="$(docker ps -q --filter "volume=${H2_VOLUME}")"
  [[ -z "$en_uso" ]] || die "el volumen ${H2_VOLUME} está en uso por un contenedor en marcha (${en_uso//$'\n'/ }); detén el backend H2 antes de migrar"
  H2_MOUNT="${H2_VOLUME}:/h2src:ro"
  echo "Origen H2: volumen ${H2_VOLUME}, base ${H2_NAME}.mv.db (montado en solo lectura)"
fi

# --- Destino MySQL --------------------------------------------------------------
MYSQL_CID="$(compose ps -q "$MYSQL_SERVICE")"
[[ -n "$MYSQL_CID" ]] || die "el servicio ${MYSQL_SERVICE} no está en marcha; arráncalo con: docker compose up -d ${MYSQL_SERVICE}"
salud="$(docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}sin-healthcheck{{end}}' "$MYSQL_CID")"
[[ "$salud" == "healthy" ]] || die "el servicio ${MYSQL_SERVICE} no está healthy (estado: ${salud})"

BACKEND_CID="$(compose ps -a -q "$BACKEND_SERVICE")"
[[ -n "$BACKEND_CID" ]] || die "no existe el contenedor ${BACKEND_SERVICE}: arráncalo una vez contra MySQL para crear el esquema y luego detenlo"
[[ "$(docker inspect --format '{{.State.Running}}' "$BACKEND_CID")" == "false" ]] \
  || die "el backend está en marcha; detenlo antes de migrar: docker compose stop ${BACKEND_SERVICE}"

# Credenciales: las mismas con las que se creó el contenedor MySQL
mysql_env() {
  docker inspect --format '{{range .Config.Env}}{{println .}}{{end}}' "$MYSQL_CID" \
    | sed -n "s/^$1=//p" | head -n 1
}
MIG_DB_NAME="$(mysql_env MYSQL_DATABASE)"
MIG_DB_USER="$(mysql_env MYSQL_USER)"
MIG_DB_PASSWORD="$(mysql_env MYSQL_PASSWORD)"
[[ -n "$MIG_DB_NAME" && -n "$MIG_DB_USER" && -n "$MIG_DB_PASSWORD" ]] \
  || die "el contenedor MySQL no define MYSQL_DATABASE, MYSQL_USER y MYSQL_PASSWORD"
export MIG_DB_NAME MIG_DB_USER MIG_DB_PASSWORD
export MIG_H2_NAME="$H2_NAME"

# --- Programa de migración --------------------------------------------------------
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

docker cp "${BACKEND_CID}:/app/app.jar" "${TMP_DIR}/app.jar" >/dev/null \
  || die "no se pudo copiar /app/app.jar del contenedor backend"

cat > "${TMP_DIR}/Migrar.java" <<'JAVA'
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;

public class Migrar {
    // Orden de inserción: padres antes que hijos (claves foráneas)
    static final String[] TABLAS = {"usuarios", "ordenes", "partidas_material", "partidas_horas"};
    // Usuarios que crea el seeder del backend al arrancar contra una base vacía
    // Usuarios sembrados por UserSeeder, identificados por usuario Y email
    static final Set<String> SEMBRADOS = Set.of("danielcruz|danielcruz1im18@gmail.com", "autorizador|autorizador@modoc.com");

    public static void main(String[] args) throws Exception {
        String h2Url = "jdbc:h2:file:/h2src/" + env("MIG_H2_NAME") + ";ACCESS_MODE_DATA=r;IFEXISTS=TRUE";
        String myUrl = "jdbc:mysql://127.0.0.1:3306/" + env("MIG_DB_NAME");
        try (Connection h2 = DriverManager.getConnection(h2Url, "sa", "");
             Connection my = DriverManager.getConnection(myUrl, env("MIG_DB_USER"), env("MIG_DB_PASSWORD"))) {

            Map<String, String> h2Tablas = tablas(h2);
            Map<String, String> myTablas = tablas(my);
            Map<String, List<String>> columnas = new LinkedHashMap<>();
            for (String t : TABLAS) {
                if (!h2Tablas.containsKey(t)) fail("El origen H2 no tiene la tabla " + t);
                if (!myTablas.containsKey(t)) fail("MySQL no tiene la tabla " + t
                        + ": arranca el backend una vez contra MySQL para crear el esquema");
                List<String> h2Cols = columnas(h2, h2Tablas.get(t));
                List<String> myCols = columnas(my, myTablas.get(t));
                if (!myCols.containsAll(h2Cols) || !h2Cols.containsAll(myCols)) {
                    fail("Las columnas de " + t + " no coinciden. H2=" + h2Cols + " MySQL=" + myCols);
                }
                columnas.put(t, h2Cols);
            }

            // Seguridad: nunca mezclar con datos ya existentes en MySQL
            for (String t : new String[]{"ordenes", "partidas_material", "partidas_horas"}) {
                long n = contar(my, myTablas.get(t));
                if (n > 0) fail("MySQL ya tiene " + n + " filas en " + t + "; no se migra sobre datos existentes");
            }
            try (Statement st = my.createStatement();
                 ResultSet rs = st.executeQuery("SELECT usuario, email FROM " + myTablas.get("usuarios"))) {
                while (rs.next()) {
                    if (!SEMBRADOS.contains(rs.getString(1) + "|" + rs.getString(2))) {
                        fail("MySQL ya tiene usuarios distintos de los sembrados por defecto (" + rs.getString(1)
                                + "); no se migra sobre datos existentes");
                    }
                }
            }

            my.setAutoCommit(false);
            try {
                try (Statement st = my.createStatement()) {
                    int borrados = st.executeUpdate("DELETE FROM " + myTablas.get("usuarios"));
                    System.out.println("Usuarios sembrados borrados en MySQL: " + borrados);
                }
                for (String t : TABLAS) {
                    int n = copiar(h2, h2Tablas.get(t), my, myTablas.get(t), columnas.get(t));
                    System.out.println("Copiadas " + n + " filas de " + t);
                }
                my.commit();
            } catch (Exception e) {
                my.rollback();
                throw e;
            }
            my.setAutoCommit(true);

            // Los siguientes ids generados continúan después del mayor id migrado
            for (String t : TABLAS) {
                long siguiente;
                try (Statement st = my.createStatement();
                     ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(id), 0) + 1 FROM " + myTablas.get(t))) {
                    rs.next();
                    siguiente = rs.getLong(1);
                }
                try (Statement st = my.createStatement()) {
                    st.execute("ALTER TABLE " + myTablas.get(t) + " AUTO_INCREMENT = " + siguiente);
                }
            }

            // Verificación: mismo número de filas y mismo contenido, fila por fila
            boolean ok = true;
            for (String t : TABLAS) {
                List<String> origen = volcar(h2, h2Tablas.get(t), columnas.get(t));
                List<String> destino = volcar(my, myTablas.get(t), columnas.get(t));
                boolean igual = origen.equals(destino);
                ok &= igual;
                System.out.printf("Verificación %-18s H2=%d MySQL=%d contenido=%s%n",
                        t, origen.size(), destino.size(), igual ? "idéntico" : "DIFERENTE");
            }
            if (!ok) fail("La verificación encontró diferencias entre H2 y MySQL");
            System.out.println("Migración completada.");
        }
    }

    static int copiar(Connection src, String srcTabla, Connection dst, String dstTabla, List<String> cols)
            throws SQLException {
        String lista = String.join(", ", cols);
        String marcas = String.join(", ", Collections.nCopies(cols.size(), "?"));
        String select = "SELECT " + citarH2(cols) + " FROM \"" + srcTabla + "\" ORDER BY \"" + nombreH2(src, srcTabla, "id") + "\"";
        int n = 0;
        try (Statement st = src.createStatement();
             ResultSet rs = st.executeQuery(select);
             PreparedStatement ins = dst.prepareStatement(
                     "INSERT INTO " + dstTabla + " (" + lista + ") VALUES (" + marcas + ")")) {
            while (rs.next()) {
                for (int i = 1; i <= cols.size(); i++) {
                    ins.setObject(i, valor(rs, i));
                }
                ins.addBatch();
                n++;
            }
            ins.executeBatch();
        }
        return n;
    }

    /** Converts JDBC values to types both drivers handle without time zone or charset surprises. */
    static Object valor(ResultSet rs, int i) throws SQLException {
        Object v = rs.getObject(i);
        if (v == null) return null;
        if (v instanceof java.sql.Date d) return d.toLocalDate();
        if (v instanceof Timestamp ts) return ts.toLocalDateTime();
        if (v instanceof Number || v instanceof Boolean || v instanceof String
                || v instanceof java.time.temporal.Temporal) return v;
        return rs.getString(i); // ENUM and other vendor types: their text value
    }

    static List<String> volcar(Connection c, String tabla, List<String> cols) throws SQLException {
        boolean esH2 = c.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("h2");
        String select = esH2
                ? "SELECT " + citarH2(cols) + " FROM \"" + tabla + "\" ORDER BY \"" + nombreH2(c, tabla, "id") + "\""
                : "SELECT " + String.join(", ", cols) + " FROM " + tabla + " ORDER BY id";
        List<String> filas = new ArrayList<>();
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(select)) {
            while (rs.next()) {
                StringBuilder fila = new StringBuilder();
                for (int i = 1; i <= cols.size(); i++) {
                    fila.append(cols.get(i - 1)).append('=').append(normalizar(valor(rs, i))).append('|');
                }
                filas.add(fila.toString());
            }
        }
        return filas;
    }

    static String normalizar(Object v) {
        if (v == null) return "<null>";
        if (v instanceof Number n) return new BigDecimal(n.toString()).stripTrailingZeros().toPlainString();
        return v.toString();
    }

    /** Lower-case table name -> real name (H2 stores unquoted names in upper case). */
    static Map<String, String> tablas(Connection c) throws SQLException {
        Map<String, String> m = new HashMap<>();
        boolean esH2 = c.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("h2");
        try (ResultSet rs = c.getMetaData().getTables(esH2 ? null : c.getCatalog(), esH2 ? "PUBLIC" : null,
                "%", null)) {
            while (rs.next()) {
                String nombre = rs.getString("TABLE_NAME");
                m.put(nombre.toLowerCase(Locale.ROOT), nombre);
            }
        }
        return m;
    }

    static List<String> columnas(Connection c, String tabla) throws SQLException {
        boolean esH2 = c.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("h2");
        List<String> cols = new ArrayList<>();
        try (ResultSet rs = c.getMetaData().getColumns(esH2 ? null : c.getCatalog(), esH2 ? "PUBLIC" : null,
                tabla, "%")) {
            while (rs.next()) cols.add(rs.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
        }
        Collections.sort(cols);
        return cols;
    }

    static String nombreH2(Connection c, String tabla, String col) throws SQLException {
        try (ResultSet rs = c.getMetaData().getColumns(null, "PUBLIC", tabla, "%")) {
            while (rs.next()) {
                String n = rs.getString("COLUMN_NAME");
                if (n.equalsIgnoreCase(col)) return n;
            }
        }
        throw new SQLException("Columna " + col + " no encontrada en " + tabla);
    }

    static String citarH2(List<String> cols) {
        // H2 guarda los identificadores sin comillas en mayúsculas
        List<String> citadas = new ArrayList<>();
        for (String col : cols) citadas.add("\"" + col.toUpperCase(Locale.ROOT) + "\"");
        return String.join(", ", citadas);
    }

    static long contar(Connection c, String tabla) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + tabla)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    static String env(String nombre) {
        String v = System.getenv(nombre);
        if (v == null || v.isEmpty()) fail("Falta la variable " + nombre);
        return v;
    }

    static void fail(String mensaje) {
        System.err.println("ERROR: " + mensaje);
        System.exit(2);
    }
}
JAVA

echo "Migrando hacia MySQL (servicio ${MYSQL_SERVICE}, base ${MIG_DB_NAME})..."
# shellcheck disable=SC2016 # las variables se expanden dentro del contenedor
docker run --rm \
  --network "container:${MYSQL_CID}" \
  -v "${H2_MOUNT}" \
  -v "${TMP_DIR}:/work:ro" \
  -e MIG_H2_NAME -e MIG_DB_NAME -e MIG_DB_USER -e MIG_DB_PASSWORD \
  "$JDK_IMAGE" \
  sh -ec '
    mkdir -p /tmp/lib && cd /tmp/lib
    jars=$(jar tf /work/app.jar | grep -E "^BOOT-INF/lib/(h2|mysql-connector-j)-[0-9][^/]*\.jar$")
    [ -n "$jars" ] || { echo "ERROR: app.jar no incluye los drivers H2 y MySQL" >&2; exit 2; }
    # shellcheck disable=SC2086
    jar xf /work/app.jar $jars
    java -cp "/tmp/lib/BOOT-INF/lib/*" /work/Migrar.java
  '

echo "Listo. Arranca el backend: docker compose up -d ${BACKEND_SERVICE}"
