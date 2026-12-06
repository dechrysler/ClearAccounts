---
name: backend-spring
description: Convenciones del backend de ClearAccounts (Spring Boot + PostgreSQL en la carpeta backend/). Úsala antes de crear o modificar endpoints, entidades, autenticación, subida de imágenes, el endpoint de sincronización, docker-compose o la configuración del backend. Mantiene el código coherente con el contrato de docs/modelo-datos-y-api.md.
---

# Backend de ClearAccounts (Spring Boot)

Lo mantiene Marcos en `dev/marcos`. Es una propuesta: si Marcos decide otra cosa, se actualizan esta skill y `docs/arquitectura.md` §13.

## Regla 0: el contrato manda

1. Antes de tocar nada, lee `docs/modelo-datos-y-api.md`.
2. Si un cambio afecta al JSON, a un endpoint o a una tabla, **propónselo al humano antes** y, si se aprueba, actualiza el documento (y su historial) en el mismo cambio.
3. Recuerda al humano que avise al equipo: el `ApiService` y los modelos de la app dependen del contrato.

## Stack

- Spring Boot (última versión estable de start.spring.io), Java 25 (o 21) y Maven con wrapper (`mvnw`, `mvnw.cmd`).
- Dependencias:
  - `spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa` y `spring-boot-starter-validation`;
  - `spring-boot-starter-security` (login con `AuthenticationManager`, BCrypt, cadena de filtros);
  - `spring-boot-starter-security-oauth2-resource-server` (valida los JWT con Nimbus, incluido);
  - `postgresql` (runtime);
  - `spring-boot-starter-security-test` (solo test, para `jwt()` de MockMvc).
- **Librerías en el backend**: se pueden usar librerías y herramientas ya hechas del ecosistema Spring/Java (Spring Security, starters de Spring Boot…) en vez de programarlo a mano. Criterio: que sean conocidas y mantenidas, que se apunten en `docs/arquitectura.md` §13 con para qué sirven y que el equipo sepa explicarlas. Sigue prohibido subir secretos al repositorio.
- No uses `jjwt` ni otras librerías de JWT: con el resource server de Spring ya viene Nimbus.

## Estructura

```text
backend/
├── pom.xml · mvnw · mvnw.cmd · .mvn/
├── docker-compose.yml        PostgreSQL (y, si se quiere, el propio backend)
├── .env.example              variables de ejemplo (el .env real NO se sube: el repo es público)
└── src/main/java/es/upm/clearaccounts/backend/
    ├── ClearAccountsBackendApplication.java
    ├── common/      ApiException, ErrorResponse, GlobalExceptionHandler
    ├── auth/        AuthController, AuthService, JwtService, PendingRegistration, DTOs
    ├── security/    SecurityConfig, DbUserDetailsService, AppUserDetails, handlers JSON
    ├── user/        User, UserRepository, UserController (/api/me), UserService, UserDto
    ├── category/    Category, CategoryRepository, CategorySeeder
    ├── group/       ExpenseGroup, GroupMember, repositorios, GroupController, GroupService
    ├── expense/     Expense, ExpenseSplit, repositorios, ExpenseController, ExpenseService, ExpenseRequest
    ├── settlement/  Settlement, SettlementRepository, SettlementController, SettlementService
    ├── sync/        SyncController, SyncService, SyncResponse
    └── image/       ImageController, ImageStorageService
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
  - públicas: `GET /api/health`, `POST /api/auth/register`, `/api/auth/register/**`, `POST /api/auth/login` y `/error`;
  - todo lo demás, autenticado con `Authorization: Bearer <jwt>`;
  - `oauth2ResourceServer().jwt(...)` valida firma y caducidad con el `JwtDecoder` (misma clave que `JwtService`);
  - sin sesión HTTP (STATELESS) y sin CSRF (la API no usa cookies).
- Login: `AuthService` llama a `AuthenticationManager`, que carga el usuario con `DbUserDetailsService` y compara con BCrypt. Cualquier fallo → 401 `BAD_CREDENTIALS`.
- `@AuthenticationPrincipal Jwt` da el token validado en los controladores; el id del usuario se lee de `jwt.getSubject()`.
- Los filtros de seguridad van **antes** del `@RestControllerAdvice`: 401/403 se escriben con `RestAuthenticationEntryPoint` y `RestAccessDeniedHandler` en el JSON del contrato.
- `POST /api/auth/logout` responde 204 pero no invalida el JWT (la app borra su copia); el token sigue valiendo hasta `exp`.
- Nunca escribas tokens, claves ni contraseñas en los logs.

## Errores

- `ApiException(status, code, message)` + `@RestControllerAdvice` → `{"error": "CODE", "message": "texto en español"}`.
- Errores de validación → 400 `VALIDATION_ERROR` con el primer campo que falla.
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
- **Código de invitación**: 6 dígitos con `SecureRandom`; si choca con uno existente (restricción única), se genera otro.
- **Unirse**: si ya era miembro, devuelve el grupo sin error.
- **Borrado lógico**: `deleted = true` y se actualiza `updatedAt`. Los endpoints normales filtran `deleted = false`; la sincronización incluye los borrados.

## Sincronización (`GET /api/sync?since=`)

- Guarda `now = System.currentTimeMillis()` **antes** de consultar y devuélvelo como `serverTime`.
- Filtra con `updatedAt >= since`: las repeticiones no importan porque la app hace «insertar o reemplazar».
- Visibilidad: la de `docs/modelo-datos-y-api.md` §5.1.
- Para los grupos en los que el usuario entró después de `since` (`joinedAt >= since`), devuelve **todo** su contenido aunque sea antiguo.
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
  - `APP_UPLOAD_DIR` (por defecto `./uploads`) y `PORT` (8080).
- `spring.jpa.hibernate.ddl-auto=update` para ir rápido, o Flyway con migraciones SQL versionadas (decide Marcos y lo apunta en `docs/arquitectura.md` §13).
- `docker-compose.yml` con `postgres` (volumen persistente y variables desde `.env`). En el repo va `.env.example`, nunca `.env`.

## Tests

- Unitarios para las reglas de los services (validación de repartos, permisos, código de invitación).
- La CI de GitHub no tiene PostgreSQL: o los tests no necesitan base de datos, o usan Testcontainers (Docker sí está disponible en la CI).
- Pruebas manuales con `curl` o Postman (ejemplos en `docs/modelo-datos-y-api.md` §8).

## Lista para un endpoint nuevo

1. Contrato actualizado y aprobado (`docs/modelo-datos-y-api.md` + historial).
2. DTO de petición y de respuesta.
3. Reglas en el service (permisos, validaciones, `updatedAt`).
4. Controller y códigos de error.
5. Anotaciones de Swagger (`@Operation`, `@ApiResponse` por cada código y `@SecurityRequirements` si es público), y `@Schema` en los DTOs.
6. Test y prueba con `curl`.
7. Si afecta a la sincronización, `SyncService` actualizado.
8. Aviso al equipo si cambia algo que use la app.

## Despliegue (servidor de Marcos)

- Compilar con `./mvnw -B package`.
- Ejecutar el jar con las variables de entorno, detrás de un proxy inverso con HTTPS (Caddy o Nginx).
- No hace falta CORS: el cliente es una app móvil, no un navegador.
