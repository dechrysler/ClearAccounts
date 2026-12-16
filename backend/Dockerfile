# ============================================================================
# Imagen Docker del backend de ClearAccounts
# ============================================================================
# Una "imagen" es la plantilla de la que Docker crea el contenedor. Esta es
# "multi-etapa": usa DOS imágenes seguidas dentro del mismo archivo.
#
#   1. Etapa "build": tiene el JDK y Maven (pesan mucho) y sirve para COMPILAR
#      el proyecto y generar el .jar.
#   2. Etapa "runtime": solo tiene Java para EJECUTAR (el JRE). Copia el .jar
#      de la etapa anterior y descarta todo lo demás.
#
# Así la imagen final no lleva Maven, ni el código fuente, ni las dependencias
# de compilación: es más pequeña y tiene menos cosas que atacar. Y quien la
# usa no necesita tener Java ni Maven instalados: solo Docker.
#
# Se construye con "docker compose up -d --build" (ver docker-compose.yml).
# ============================================================================

# --- Etapa 1: compilar ------------------------------------------------------
# Imagen oficial con Maven y el JDK 25 (la misma versión de Java que el pom.xml).
FROM maven:3-eclipse-temurin-25 AS build

WORKDIR /build

# Primero se copia SOLO el pom.xml y se descargan las dependencias. Docker
# guarda en caché cada paso ("capa"): mientras el pom.xml no cambie, esta capa
# (la lenta, porque descarga cientos de MB) se reutiliza y no se repite al
# modificar el código.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# Ahora sí, el código fuente. Si cambia, solo se repite desde aquí.
COPY src ./src

# Genera el .jar ejecutable en target/. Los tests ya se ejecutan con
# "mvnw test" en desarrollo; aquí se omiten para construir más rápido.
RUN mvn -B -q package -DskipTests

# --- Etapa 2: ejecutar ------------------------------------------------------
# Imagen oficial con solo el JRE 25 (Java para ejecutar, sin compilador).
FROM eclipse-temurin:25-jre

WORKDIR /app

# Usuario sin privilegios: si alguien consiguiera ejecutar código dentro del
# contenedor, no sería "root".
RUN groupadd --system app && useradd --system --gid app --no-create-home app

# Carpeta donde el backend guardará las imágenes subidas (APP_UPLOAD_DIR por
# defecto es ./uploads, relativa a /app). Se crea con dueño "app" para que el
# usuario sin privilegios pueda escribir en ella.
RUN mkdir /app/uploads && chown app:app /app/uploads

# Copia el .jar desde la etapa "build" (solo ese archivo) y se lo da al usuario.
COPY --from=build --chown=app:app /build/target/backend-0.0.1-SNAPSHOT.jar /app/app.jar

USER app

# Documenta que la aplicación escucha en el 8080 (el mapeo real de puertos
# se hace en docker-compose.yml).
EXPOSE 8080

# Los secretos (DB_PASSWORD, JWT_SECRET...) NO están en la imagen: llegan como
# variables de entorno cuando se crea el contenedor (ver docker-compose.yml).
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
