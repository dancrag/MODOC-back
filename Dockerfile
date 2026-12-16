# Dockerfile para backend Spring Boot
FROM eclipse-temurin:21-jdk-alpine AS builder

WORKDIR /app

# Copiar archivos Maven
COPY domain/pom.xml .
COPY domain/mvnw* .
COPY domain/.mvn .mvn

# Descargar dependencias
RUN chmod +x mvnw && ./mvnw dependency:go-offline

# Copiar código fuente
COPY domain/src src

# Compilar
RUN ./mvnw clean package -DskipTests

# Imagen final
FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# Copiar JAR del builder
COPY --from=builder /app/target/domain-0.0.1-SNAPSHOT.jar app.jar

# Variables de entorno
ENV SPRING_PROFILES_ACTIVE=docker
ENV SERVER_PORT=8080

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
