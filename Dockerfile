# =============================================================================
# Ferretería V&M — Dockerfile Multi-Stage (Single-Container Same-Origin)
# Optimizado para Render Free (512 MB RAM) + Neon PostgreSQL
# =============================================================================

# Etapa 1: Compilar Frontend React/Vite en modo SPA standalone
FROM node:22-alpine AS frontend-builder
WORKDIR /app/frontend

COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci

COPY frontend/ ./
RUN npm run build:standalone

# Etapa 2: Empaquetar Backend Spring Boot con el SPA embebido en static/
FROM maven:3.9-eclipse-temurin-21-alpine AS backend-builder
WORKDIR /app/backend

COPY backend/pom.xml ./
RUN mvn -B -q dependency:go-offline

COPY backend/src ./src
RUN rm -rf src/main/resources/static && mkdir -p src/main/resources/static
COPY --from=frontend-builder /app/frontend/dist/client/ src/main/resources/static/
RUN if [ ! -f src/main/resources/static/index.html ] && [ -f src/main/resources/static/_shell.html ]; then \
      mv src/main/resources/static/_shell.html src/main/resources/static/index.html; \
    fi && \
    test -f src/main/resources/static/index.html

RUN mvn -B -DskipTests package

# Etapa 3: Imagen runtime mínima (JRE 21 + usuario no-root + tuning 512 MB RAM)
FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=backend-builder /app/backend/target/ferreteria-vm-api-*.jar /app/app.jar
RUN chown appuser:appgroup /app/app.jar

USER appuser

ENV SERVER_ADDRESS=0.0.0.0 \
    PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=70.0 -XX:+UseSerialGC -Djava.security.egd=file:/dev/./urandom"

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
