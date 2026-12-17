---
name: backend-spring
description: Convenciones del backend de ClearAccounts (Spring Boot + PostgreSQL en la carpeta backend/). Úsala antes de crear o modificar endpoints, entidades, autenticación, subida de imágenes, el endpoint de sincronización, docker-compose o la configuración del backend. Mantiene el código coherente con el contrato de docs/modelo-datos-y-api.md.
---

# Backend de ClearAccounts (Spring Boot)

Lo mantiene Marcos en `dev/marcos`. Es una propuesta: si Marcos decide otra cosa, se actualizan esta skill y `docs/arquitectura.md` §13.

> **Estado (17/12/2026):** el backend está implementado y probado hasta **B07** (`GET /api/sync` y `PUT /api/me` incluidos), con **115 tests en verde**. De momento **solo corre en local con Docker** en el PC de cada uno; el despliegue en el servidor de Marcos (B08) está **pendiente**. Contrato: `docs/modelo-datos-y-api.md`; arranque local: `docs/estado-del-proyecto.md` §3.

## Regla 0: el contrato manda

1. Antes de tocar nada, lee `docs/modelo-datos-y-api.md`.
2. Si un cambio afecta al JSON, a un endpoint o a una tabla, **propónselo al humano antes** y, si se aprueba, actualiza el documento (y su historial) en el mismo cambio.
3. Recuerda al humano que avise al equipo: el `ApiService` y los modelos de la app dependen del contrato.

## Stack

- Spring Boot (última versión estable de start.spring.io), Java 25 (o 21) y Maven con wrapper (`mvnw`, `mvnw.cmd`).
- Dependencias:
  - `spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa` y `spring-boot-starter-validation`;
  - `spring-boot-starter-security` (BCrypt y cadena de filtros);
  - `spring-boot-starter-security-oauth2-resource-server` (valida los JWT con Nimbus, incluido);
  - `spring-boot-starter-mail` (envío del código; en local lo recibe **Mailpit**);
  - `springdoc-openapi-starter-webmvc-ui` (OpenAPI en `/v3/api-docs` y Swagger UI en `/swagger-ui.html`);
  - `postgresql` (runtime);
  - `spring-boot-starter-security-test` (solo test, para `jwt()` de MockMvc).
- **Librerías en el backend**: se pueden usar librerías y herramientas ya hechas del ecosistema Spring/Java (Spring Security, starters de Spring Boot…) en vez de programarlo a mano. Criterio: que sean conocidas y mantenidas, que se apunten en `docs/arquitectura.md` §13 con para qué sirven y que el equipo sepa explicarlas. Sigue prohibido subir secretos al repositorio.
- No uses `jjwt` ni otras librerías de JWT: con el resource server de Spring ya viene Nimbus.

## Estructura

```text
backend/
├── pom.xml · mvnw · mvnw.cmd · .mvn/
├── Dockerfile · .dockerignore   imagen multi-etapa del backend (build con Maven, runtime con JRE; el .env nunca entra)
├── docker-compose.yml        postgres, mailpit y backend
├── .env.example              variables de ejemplo (el .env real NO se sube: el repo es público)
└── src/main/java/es/upm/clearaccounts/backend/
    ├── ClearAccountsBackendApplication.java
    ├── common/      ApiException, ErrorResponse, GlobalExceptionHandler, HealthController, OpenApiConfig, CurrentUser, Emails
    ├── auth/        AuthController, AuthService, JwtService, PendingRegistration(+Repository), RegisterRequest, VerifyRequest, ResendCodeRequest, LoginRequest, AuthResponse, MessageResponse
    ├── mail/        EmailService
    ├── security/    SecurityConfig (cadena de filtros, JwtDecoder y errores 401/403 en JSON)
    ├── user/        User, UserRepository, UserController (/api/me y PUT /api/me), UserService, UserDto, UpdateMeRequest
    ├── category/    Category, CategoryRepository, CategoryController, CategoryService, CategoryDto, CategorySeeder
    ├── group/       ExpenseGroup, GroupMember, repositorios, GroupController, GroupService, GroupRequest, GroupDto, JoinGroupRequest, GroupMemberDto, GroupType, JpaGroupMembershipChecker
    ├── expense/     Expense, ExpenseSplit, repositorios, ExpenseController, ExpenseService, ExpenseRequest, ExpenseDto, ExpenseSplitDto, PaymentMethod, SplitType, GroupMembershipChecker
    ├── settlement/  Settlement, SettlementRepository, SettlementController, SettlementService, SettlementRequest, SettlementDto
    ├── sync/        SyncController, SyncService, SyncResponse
    └── image/       ImageController, ImageStorageService, ImageUploadResponse, ImageWebConfig
```

## Capas

- **Controller**: HTTP y validación de los DTOs (`@Valid`). No tiene lógica.
- **Service**: reglas de negocio, permisos y `@Transactional`.
- **Repository**: Spring Data JPA.
- Nunca se devuelven entidades JPA: se devuelven **DTOs** (records de Java) con los nombres exactos del contrato.

## Convenciones del JSON

- Nombres `camelCase` e ids `long`.
- Dinero en céntimos (`amountCents`, `long`).
- Fechas de gasto y de liquidación como `LocalDate` → `"yyyy-MM-dd"`.
- `createdAt`, `updatedAt` y `serverTime` como `long` en ms, **siempre con la hora del servidor** (`System.currentTimeMillis()`).
- Las rutas de imagen son **relativas** (`images/<uuid>.jpg`), nunca URLs absolutas.

## Autenticación

- Registro verificado y login devuelven `{token, user}`, donde `token` es un **JWT firmado con HS256** (`JwtService`): `iss=clearaccounts`, `sub` = id del usuario, `email`, `iat` y `exp` = 30 días. No hay tabla `sessions`.
- Contraseñas con `BCryptPasswordEncoder`; el correo se guarda en minúsculas y sin espacios.
- `SecurityConfig` define la cadena de filtros:
  - públicas: `GET /api/health`, `POST /api/auth/register`, `/api/auth/register/**`, `POST /api/auth/login`, `GET /images/**` (iconos de categoría y archivos subidos con UUID, sin token para que el `ImageLoader` de la app sea sencillo), `/error` y, solo por `GET`, las rutas de Swagger (`/v3/api-docs`, `/v3/api-docs/**`, `/swagger-ui.html`, `/swagger-ui/**`); con `SWAGGER_ENABLED=false` estas dan 404;
  - todo lo demás, autenticado con `Authorization: Bearer <jwt>` (incluido `GET /api/categories`, que sin token da 401);
  - `oauth2ResourceServer().jwt(...)` valida con el `JwtDecoder` (misma clave que `JwtService`): firma HS256, `iss` = `clearaccounts`, `exp` obligatorio y no pasado, y `sub` obligatorio y numérico;
  - sin sesión HTTP (STATELESS) y sin CSRF (la API no usa cookies).
- **Login a mano**: `AuthService.login` busca con `UserRepository.findByEmail` y compara con `passwordEncoder.matches`; si el correo no existe compara contra `dummyHash` (mismo tiempo de respuesta). Cualquier fallo → 401 `BAD_CREDENTIALS`. No hay `AuthenticationManager` ni `UserDetailsService`.
- En los controladores: `@AuthenticationPrincipal Jwt jwt` y `CurrentUser.id(jwt)` para el id del usuario (nunca `Long.parseLong(jwt.getSubject())` suelto).
- Los filtros de seguridad van **antes** del `@RestControllerAdvice`: los 401/403 los escriben dos lambdas de `SecurityConfig` (`writeError`) con el JSON del contrato.
- `POST /api/auth/logout` responde 204 pero no invalida el JWT (la app borra su copia); el token sigue valiendo hasta `exp`.
- Nunca escribas tokens, claves ni contraseñas en los logs.

## Errores

- `ApiException(status, code, message)` + `@RestControllerAdvice` → `{"error": "CODE", "message": "texto en español"}`.
- Errores de validación → 400 `VALIDATION_ERROR` con el primer campo que falla.
- `DataIntegrityViolationException` → 409 `CONFLICT` genérico en `GlobalExceptionHandler`. Cada servicio traduce sus casos concretos a un error propio (p. ej. `AuthService.verify` → `EMAIL_TAKEN`).
- Códigos: los de la tabla de `docs/modelo-datos-y-api.md` §6.

## Reglas de negocio que comprueba el servidor

- **Pertenencia**: para cualquier operación de un grupo, el usuario es miembro (si no, 403 `NOT_MEMBER`).
- **Solo el creador** edita o borra un gasto o una liquidación, y edita un grupo (403 `NOT_CREATOR`).
- **Gasto compartido**:
  - el pagador y los participantes son miembros;
  - las partes suman `amountCents`;
  - con `PERCENT`, los `percentBp` suman 10000;
  - si algo de esto falla: 400 `SPLIT_MISMATCH`.
  - Las partes las calcula la app: el servidor **valida, no recalcula**.
- **Gasto personal**: `groupId`, `splitType` y `splits` a null; el servidor pone `payerId` = el usuario del token. `groupId` no se puede cambiar al editar.
- **Código de invitación**: 6 dígitos con `SecureRandom`; si choca con uno existente (restricción única), se genera otro. Unirse con un código inexistente → 404 `INVALID_CODE`; código con formato inválido → 400 `VALIDATION_ERROR`.
- **Unirse**: si ya era miembro, devuelve el grupo sin error.
- **Grupos**: solo el creador edita (`PUT /api/groups/{id}`, 403 `NOT_CREATOR`); el código de invitación nunca cambia al editar.
- **Perfil (`PUT /api/me`)**: `name` 2–40; `avatarUrl` null o empieza por `images/`; si falla, 400 `VALIDATION_ERROR`.
- **Liquidaciones**: crear exige que pagador y receptor sean miembros (403 `NOT_MEMBER`) y el grupo existir y no estar borrado (404 `NOT_FOUND`); borrar solo lo puede el creador (403 `NOT_CREATOR`) y si ya estaba borrada da 404 `NOT_FOUND`.
- **Borrado lógico**: `deleted = true` y se actualiza `updatedAt`. Los endpoints normales filtran `deleted = false`; la sincronización incluye los borrados.

## Sincronización (`GET /api/sync?since=`)

- Guarda `now = System.currentTimeMillis()` **antes** de consultar y devuélvelo como `serverTime`.
- Filtra con `updatedAt >= since`: las repeticiones no importan porque la app hace «insertar o reemplazar».
- Visibilidad: la de `docs/modelo-datos-y-api.md` §5.1.
- `users` se devuelven **siempre completos** (usuario del token y miembros de sus grupos) y `categories` **siempre completas**, sin filtrar por `since`.
- `groups`, `members`, `expenses` y `settlements`: los visibles para mí con `updatedAt >= since`, incluidos los borrados.
- Para los grupos en los que el usuario entró después de `since` (`joinedAt >= since`), devuelve **todo** su contenido aunque sea antiguo (equivale a `since = 0` para ese grupo).
- Cualquier cambio en un gasto (incluidas sus partes) actualiza su `updatedAt`.

## Imágenes

- `spring.servlet.multipart.max-file-size=5MB`; solo `image/jpeg` e `image/png`.
- Se guardan en `${APP_UPLOAD_DIR}/<uuid>.jpg` y se devuelve `{"url": "images/<uuid>.jpg"}`.
- Se sirven en `GET /images/**` (por ejemplo con `addResourceHandlers` apuntando a `file:${APP_UPLOAD_DIR}/`).
- Los iconos de categoría van en `src/main/resources/static/images/categories/` y se sirven en `images/categories/…`.

## Configuración

- `application.yml` importa `backend/.env` (`spring.config.import: optional:file:.env[.properties]`) y lee variables de entorno:
  - `DB_URL` (por defecto `jdbc:postgresql://localhost:5432/clearaccounts`), `DB_USER` y `DB_PASSWORD` (**obligatoria, sin valor por defecto**);
  - `JWT_SECRET` (**obligatoria, sin valor por defecto**: clave HS256 de al menos 32 bytes; en local va en `backend/.env`, en el servidor como variable de entorno) y `JWT_EXPIRATION_DAYS` (30 por defecto);
  - nunca se escribe un secreto como valor por defecto en `application.yml`: el repo es público. Los tests usan `src/test/resources/application.properties` con valores claramente falsos;
  - `SWAGGER_ENABLED` (`true` por defecto; en el servidor de despliegue, `false`);
  - `APP_UPLOAD_DIR` (por defecto `./uploads`) y `PORT` (8080).
- `spring.jpa.hibernate.ddl-auto=update` (decidido por Marcos; sin Flyway).
- **Filas antiguas (desde B08, 17/12/2026):** el servidor ya tiene datos reales, así que `ddl-auto=update` debe poder aplicar cualquier cambio sobre tablas con filas: las columnas nuevas admiten `null` o llevan valor por defecto; no se renombran ni se borran columnas ni se cambia su tipo. `docker compose down -v` solo vale para la BD **local**. Ver [`backend-guia.md` §9.1](../../../docs/backend-guia.md#91-cambiar-el-backend-sin-romper-el-servidor).
- **Swagger mínimo**: `@Tag` en el controlador, `@Operation(summary)` en cada método y `@SecurityRequirements` vacío en los públicos. Sin `@ApiResponse`: los errores se documentan en el contrato.
- `docker-compose.yml` con `postgres` (volumen persistente y variables desde `.env`), `mailpit` y `backend` (construido con el `Dockerfile`). En el repo va `.env.example`, nunca `.env`. En el compose local `uploads` **no** está en un volumen: las imágenes subidas se pierden al recrear el contenedor (`docker compose up -d --build backend`), aceptable en local; el volumen entra con el despliegue (B08).
- **Backend en Docker** (el equipo de Android no necesita Java): `docker compose up -d --build` en `backend/`. Dentro de Docker el servicio `backend` recibe `DB_URL=jdbc:postgresql://postgres:5432/…` y `MAIL_HOST=mailpit` (los servicios se llaman por su nombre, no por `localhost`); `DB_PASSWORD` y `JWT_SECRET` llegan como variables de entorno desde `.env`, que `.dockerignore` deja fuera de la imagen. Si cambias dependencias o código, reconstruye con `docker compose up -d --build backend`.
- **Desarrollo con `mvnw`**: `docker compose up -d postgres mailpit` y `.\mvnw.cmd spring-boot:run`. Si el contenedor `backend` está arriba, ocupa el 8080: páralo con `docker compose stop backend`.

## Tests

- Unitarios para las reglas de los services (validación de repartos, permisos, código de invitación).
- La CI de GitHub no tiene PostgreSQL: o los tests no necesitan base de datos, o usan Testcontainers (Docker sí está disponible en la CI).
- Pruebas manuales con `curl` o Postman (ejemplos en `docs/modelo-datos-y-api.md` §8).

## Lista para un endpoint nuevo

1. Contrato actualizado y aprobado (`docs/modelo-datos-y-api.md` + historial).
2. **DTO** de petición y de respuesta como `record` (con las validaciones de `jakarta.validation`).
3. **Controller fino** con `@Operation(summary)` (y `@SecurityRequirements` vacío si es público): solo HTTP, `@Valid` y el código de respuesta.
4. **Service** con las reglas (permisos, validaciones, `updatedAt`) y `ApiException` para los errores previstos.
5. **2–4 tests** de las reglas que pueden fallar (no de cada getter).
6. **Contrato actualizado** (`docs/modelo-datos-y-api.md` y su historial) y prueba con `curl` o Swagger.
7. Si afecta a la sincronización, `SyncService` actualizado.
8. Aviso al equipo si cambia algo que use la app.

## Despliegue (servidor de Marcos) - HECHO (B08, 17/12/2026)

> **Estado (17/12/2026):** el backend corre en local con Docker en el PC de cada uno y está
> desplegado en `https://api-clearaccounts.marcoszhou.dev` (`backend/docker-compose.prod.yml`, `docs/backend-guia.md` §9).
> La app apunta al servidor por defecto (`clearaccounts.backend=prod` en `local.properties`);
> para el backend local, `clearaccounts.backend=local`. El servidor solo lo actualiza Marcos
> tras fusionar en `main`, y ya tiene datos reales: columnas nuevas con `null` o valor por
> defecto, sin renombrar ni borrar columnas, y variables nuevas también en
> `docker-compose.prod.yml` (§9.1).

Lo que hay que saber si se toca el despliegue:
- Compilar con `./mvnw -B package`.
- Ejecutar el jar con las variables de entorno, detrás de un proxy inverso con HTTPS (Caddy o Nginx); `SWAGGER_ENABLED=false`.
- SMTP real en lugar de Mailpit y un volumen para `APP_UPLOAD_DIR` (las imágenes subidas).
- Los secretos van en el `.env` del servidor (600, fuera de git); el backend no publica puertos y se une a la red externa `proxy`.
- No hace falta CORS: el cliente es una app móvil, no un navegador.
