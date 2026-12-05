# Backend de ClearAccounts

Servidor del proyecto: **Spring Boot + PostgreSQL**, en Java. La app Android habla con él
por HTTP (JSON). Esta carpeta contiene el esqueleto inicial: solo el endpoint de salud
(`GET /api/health`), la configuración y los servicios de desarrollo.

## Qué hay aquí

| Archivo / carpeta | Para qué sirve |
|---|---|
| `pom.xml` | Dependencias y configuración de Maven (el "gestor" del proyecto Java). |
| `mvnw` / `mvnw.cmd` | Maven Wrapper: ejecuta Maven sin instalarlo (en Windows, `mvnw.cmd`). |
| `src/main/java/...` | Código Java del backend. |
| `src/main/resources/application.yml` | Puerto, base de datos y correo. |
| `src/test/java/...` | Tests (no necesitan base de datos). |
| `docker-compose.yml` | PostgreSQL y Mailpit (correo de pruebas) en contenedores. |
| `.env.example` | Ejemplo de variables de entorno. Se copia a `.env` (que no se sube a git). |

## Arrancarlo en local (Windows / PowerShell)

1. Copia el archivo de variables de entorno:

   ```powershell
   Copy-Item .env.example .env
   ```

2. Levanta PostgreSQL y Mailpit con Docker (el daemon de Docker debe estar encendido):

   ```powershell
   docker compose up -d
   ```

3. Arranca el backend:

   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

4. Comprueba que responde:

   ```powershell
   curl http://localhost:8080/api/health
   # {"status":"ok"}
   ```

5. Abre la bandeja de correo de pruebas en <http://localhost:8025> (Mailpit).

Para parar los contenedores: `docker compose down`.

## Tests

```powershell
.\mvnw.cmd test
```

El test de `HealthController` usa `@WebMvcTest`: arranca solo la parte web, así que **no
necesita PostgreSQL ni Docker**.
