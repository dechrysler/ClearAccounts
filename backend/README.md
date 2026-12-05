# Backend de ClearAccounts

Servidor del proyecto: **Spring Boot + PostgreSQL**, en Java. La app Android habla con él
por HTTP (JSON). Ahora mismo incluye el estado del servidor (`GET /api/health`), el registro
con código por correo, el login, la sesión con **JWT** (Spring Security), `GET /api/me` y el
logout.

> ¿Es tu primera vez con un backend? Lee
> [`docs/backend-guia.md`](../docs/backend-guia.md): explica los conceptos, los flujos paso a
> paso, el orden para leer el código y cómo probarlo con `curl.exe`.

## Qué hay aquí

| Archivo / carpeta | Para qué sirve |
|---|---|
| `pom.xml` | Dependencias y configuración de Maven (el "gestor" del proyecto Java). |
| `mvnw` / `mvnw.cmd` | Maven Wrapper: ejecuta Maven sin instalarlo (en Windows, `mvnw.cmd`). |
| `src/main/java/...` | Código Java del backend. |
| `src/main/resources/application.yml` | Puerto, base de datos, correo y clave de los JWT. |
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

5. Documentación interactiva: abre <http://localhost:8080/swagger-ui.html> (**Swagger UI**)
   para ver todos los endpoints y probarlos desde el navegador (el JSON de OpenAPI está en
   <http://localhost:8080/v3/api-docs>). El paso a paso, en
   [`docs/backend-guia.md` §6](../docs/backend-guia.md).

6. Abre la bandeja de correo de pruebas en <http://localhost:8025> (Mailpit).

Para parar los contenedores: `docker compose down`.

## Endpoints disponibles

| Método | Ruta | Auth | Petición | Respuesta |
|---|---|---|---|---|
| GET | `/api/health` | No | — | `200 {"status":"ok"}` |
| POST | `/api/auth/register` | No | `{name, email, password}` | `202 {message}` (envía un código al correo) |
| POST | `/api/auth/register/verify` | No | `{email, code}` | `201 {token, user}` (crea la cuenta; `token` es un JWT) |
| POST | `/api/auth/register/resend` | No | `{email}` | `202 {message}` (código nuevo) |
| POST | `/api/auth/login` | No | `{email, password}` | `200 {token, user}` (JWT) |
| POST | `/api/auth/logout` | Sí | - | `204` (sin efecto en el servidor: la app borra su token) |
| GET | `/api/me` | Sí | - | `200 User` |

«Auth: Sí» significa que hay que mandar la cabecera `Authorization: Bearer <jwt>`.
Las rutas de registro, login y health no la necesitan. El JWT caduca a los 30 días: si el
servidor responde 401, la app vuelve al login. El contrato completo (campos JSON y errores)
está en [`docs/modelo-datos-y-api.md`](../docs/modelo-datos-y-api.md) y el paso a paso para
probarlo, en [`docs/backend-guia.md`](../docs/backend-guia.md).

## Tests

```powershell
.\mvnw.cmd test
```

El test de `HealthController` usa `@WebMvcTest`: arranca solo la parte web, así que **no
necesita PostgreSQL ni Docker**. Lo mismo `AuthControllerTest` (con la seguridad real y
`jwt()` de spring-security-test), y `AuthServiceTest`/`JwtServiceTest` no arrancan Spring
(usan Mockito o crean el servicio a mano).
