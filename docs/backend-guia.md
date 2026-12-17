# Guía del backend para quien empieza

Esta guía explica, desde cero, cómo funciona el backend de ClearAccounts (la carpeta
`backend/`). Está pensada para alguien que **nunca ha hecho un login** y tiene que poder
defender el código. No sustituye a la documentación del contrato
([`modelo-datos-y-api.md`](modelo-datos-y-api.md)): la complementa explicando **por qué** y
**en qué orden** leer el código.

> Estado (17/12/2026): cubre lo hecho hasta **B07**: registro con código por correo, login,
> `GET /api/me` y `PUT /api/me`, logout (sin tabla de sesiones), categorías e imágenes, gastos,
> grupos y unirse con código, liquidaciones y `GET /api/sync?since=`, todo con JWT validado por
> Spring Security. **115 tests en verde**. Se arranca en local con Docker (ver
> [`estado-del-proyecto.md`](estado-del-proyecto.md) §3) y está **desplegado** en
> `https://api-clearaccounts.marcoszhou.dev` (B08, §9).
>
> El detalle de las rutas, el JSON y los errores de B03–B07 está en el contrato
> [`modelo-datos-y-api.md`](modelo-datos-y-api.md) §5–§6; las secciones §1–§8 de esta guía
> explican las bases de B01–B02 (lo necesario para entender el login y el JWT) y cómo probar
> cualquier endpoint con Swagger.

## Arrancar el backend en otro ordenador (equipo de Android)

Es el **camino normal para desarrollar y probar cambios**: cada uno tiene su backend en su PC
(con Mailpit y una BD que se puede borrar). El servidor de producción (§9) existe desde el
17/12/2026, pero solo lo actualiza Marcos.

Para que quien hace la app pueda probarla contra el backend real en su propio ordenador (con
`clearaccounts.backend=local` en `local.properties`; por defecto la app usa el servidor).

**Requisitos**: solo Git y Docker Desktop **abierto** (el icono de la ballena tiene que
estar quieto, no arrancando). **No hace falta Java ni Maven**: Docker compila el backend
dentro de una imagen (`backend/Dockerfile`).

```powershell
git clone https://github.com/dechrysler/ClearAccounts.git
cd ClearAccounts
git switch main
cd backend
Copy-Item .env.example .env
```

1. Abre `backend/.env` y rellena:
   - `DB_PASSWORD`: la contraseña que quieras para tu PostgreSQL local.
   - `JWT_SECRET`: una clave aleatoria. Genérala con esta línea y pega el resultado:

   ```powershell
   [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
   ```

2. Construye y arranca PostgreSQL, Mailpit y el backend (desde `backend/`):

   ```powershell
   docker compose up -d --build
   ```

   La primera vez tarda unos minutos (descarga las imágenes y las dependencias de Maven);
   las siguientes son rápidas.

3. Comprueba que funciona:
   - <http://localhost:8080/api/health> → `{"status":"ok"}`
   - <http://localhost:8080/swagger-ui.html> → probar la API desde el navegador (§6)
   - <http://localhost:8025> → Mailpit: aquí llegan los correos con el código de registro

**Desde el emulador de Android** el ordenador se llama `10.0.2.2`, no `localhost`: con
`clearaccounts.backend=local` la URL base de la app es `http://10.0.2.2:8080/` (en un móvil
por USB, `adb reverse tcp:8080 tcp:8080` y `clearaccounts.apiBaseUrl=http://localhost:8080/`).

Comandos del día a día (siempre desde `backend/`):

| Para | Comando |
|---|---|
| Ver el log del backend | `docker compose logs -f backend` (Ctrl+C sale sin pararlo) |
| Actualizar tras un `git pull` | `docker compose up -d --build backend` (reconstruye la imagen con el código nuevo) |
| Parar todo (conserva los datos) | `docker compose down` |
| Parar y borrar la base de datos | `docker compose down -v` |

### Para desarrollar el backend (Marcos)

Con Java 25, para tener recarga rápida y depurar sin reconstruir la imagen, se levantan solo
la base de datos y el correo, y el backend se arranca con Maven (déjalo abierto):

```powershell
docker compose up -d postgres mailpit
.\mvnw.cmd spring-boot:run
```

Si el contenedor `backend` está arriba ocupa el 8080: páralo antes con
`docker compose stop backend`.

Problemas típicos:

| Síntoma | Causa y solución |
|---|---|
| `docker compose` falla o dice que no encuentra el motor | Docker Desktop está apagado: ábrelo y espera a que arranque |
| `port is already allocated` por el 8080 | Hay otro backend en el 8080 (por ejemplo uno arrancado con `mvnw`): ciérralo y repite `docker compose up -d` |
| `port is already allocated` por el 5432 | Hay otro PostgreSQL local usando ese puerto: ciérralo |
| `required variable DB_PASSWORD is missing a value` (o `JWT_SECRET`) | Falta `backend/.env` o esa variable: el mensaje dice cuál. Créalo y ejecuta el comando desde `backend/` |
| Tarda mucho la primera vez | Es normal: descarga las imágenes de Docker y las dependencias de Maven (varios minutos); las siguientes veces usa la caché |
| El backend (con `mvnw`) dice `Faltan variables obligatorias: [...]` | Falta `backend/.env` o una de sus variables, o arrancaste desde otra carpeta: hazlo desde `backend/` |
| `password authentication failed` | El volumen de PostgreSQL se creó con otra contraseña: `docker compose down -v` (borra los datos locales) y vuelve a empezar |

## 1. Conceptos mínimos

- **Petición HTTP**: el móvil envía una petición a una URL con un método (`GET` para leer,
  `POST` para crear o ejecutar una acción). La respuesta lleva un **código de estado**
  (200 bien, 201 creado, 202 aceptado, 204 sin contenido, 400 datos mal, 401 no
  autenticado, 404 no existe, 409 conflicto, 500 error del servidor) y, normalmente, un
  **cuerpo**.
- **JSON**: el formato del cuerpo. Es texto con parejas `"clave": valor`:
  `{"email":"ana@example.com","password":"12345678"}`.
- **Controller → Service → Repository**:
  - **Controller** (`AuthController`): recibe HTTP, valida el JSON (`@Valid`) y elige el
    código de respuesta. No tiene lógica.
  - **Service** (`AuthService`): las reglas de negocio (comprobar el código, hashear,
    decidir errores) y las transacciones.
  - **Repository** (`UserRepository`…): acceso a la base de datos. Spring Data JPA genera
    el SQL solo a partir del nombre de los métodos (`findByEmail` → `WHERE email = ?`).
- **Entidad JPA**: una clase Java anotada con `@Entity` que representa una tabla; cada
  objeto es una fila y cada campo una columna. Hibernate (a través de Spring Data JPA) la
  traduce a SQL. Con `ddl-auto: update` crea o actualiza las tablas al arrancar.
- **DTO (record)**: objeto pequeño que sí viaja en el JSON (`UserDto`, `AuthResponse`…).
  Las entidades **nunca** se devuelven, para que no se escape el hash de la contraseña.
- **Hash vs cifrado**: cifrar es reversible (con la clave se descifra); un **hash** no se
  puede deshacer. La contraseña no se guarda: se guarda su hash. Para comprobarla, se
  vuelve a hashear lo que escribe el usuario y se comparan los hashes.
- **BCrypt y la "sal"**: BCrypt es un algoritmo de hash lento a propósito (frena la fuerza
  bruta). Además genera una **sal** aleatoria por cada hash, así dos contraseñas iguales
  dan hashes distintos y no sirven las tablas precalculadas. `passwordEncoder.encode(x)`
  crea un hash tipo `$2a$10$...`; `passwordEncoder.matches(x, hash)` dice si coincide.
- **JWT (JSON Web Token)**: el token que devuelve el servidor al registrarse o al entrar.
  Es un texto con tres partes separadas por puntos (`header.payload.firma`), en Base64URL.
  Se puede **leer** (lleva dentro el id del usuario, su correo y la caducidad) pero **no se
  puede modificar**: la firma se calcula con una clave secreta del servidor y cualquier
  cambio la rompe. Se envía en cada petición: `Authorization: Bearer <jwt>`. Caduca a los
  30 días. No confundir con **cifrar**: un JWT no oculta el contenido, solo garantiza que
  no lo ha tocado nadie.
- **Spring Security y la cadena de filtros**: Spring Security mete una serie de *filtros*
  delante de los controladores. Uno de ellos lee `Authorization: Bearer`, verifica la firma
  y la caducidad del JWT y, si está bien, apunta quién es el usuario en el
  `SecurityContext`. Si no, corta la petición con 401 antes de llegar al controlador.
  Por eso los errores 401/403 de seguridad **no** los genera `GlobalExceptionHandler` (que
  solo ve lo que lanzan los controladores), sino dos pequeñas lambdas de `SecurityConfig`
  que escriben el JSON de error (`writeError`).
- **Resource server**: una API que acepta tokens `Bearer` en cada petición. Spring Security
  guarda ahí (`oauth2ResourceServer`) su validación de JWT, aunque nosotros **no** usemos
  OAuth: solo aprovechamos el filtro que lee la cabecera, comprueba la firma y rellena el
  `SecurityContext`.
- **`SecurityContext`, `Authentication` y `@AuthenticationPrincipal`**: el
  `SecurityContext` es "quién ha hecho esta petición". Lo que hay dentro es un
  `Authentication` (autenticado o no) con un *principal* (el usuario). En `GET /api/me` el
  controlador lo recibe con `@AuthenticationPrincipal Jwt jwt` y saca el id con
  `CurrentUser.id(jwt)`.
- **Login a mano**: no usamos `AuthenticationManager` ni `UserDetailsService`. `AuthService.login`
  busca al usuario con `UserRepository.findByEmail` y compara con `passwordEncoder.matches`.
  Así hay una sola forma de comprobar contraseñas y menos piezas que explicar.
- **Ataque de tiempo y hash ficticio**: si el correo no existe y respondemos al instante,
  mientras que con un correo real BCrypt tarda ~100 ms, midiendo el tiempo se averigua qué
  correos tienen cuenta. Por eso, cuando el usuario no existe, `login` compara igualmente
  contra un **hash ficticio** (`dummyHash`): tarda lo mismo y la respuesta (401
  `BAD_CREDENTIALS`) es idéntica.
- **STATELESS y CSRF**: la seguridad es *sin estado* (el servidor no guarda sesión: cada
  petición se autentica con su JWT) y con CSRF desactivado, porque CSRF protege formularios
  que usan cookies de navegador y aquí no hay cookies.
- **Margen de 60 s del `exp`**: el validador de JWT de Spring acepta tokens hasta 60 s
  después de su caducidad, para tolerar relojes desajustados entre máquinas. Es la
  configuración por defecto y la dejamos así.
- **202 frente a 201**: `201 Created` = "he creado el recurso" (verify crea la cuenta);
  `202 Accepted` = "he recibido la petición pero aún no está hecho" (register solo
  envía un código; la cuenta no existe todavía).
- **Transacción**: un bloque de operaciones de base de datos que se guarda **entero o
  nada** (`@Transactional`). Si salta una excepción, se deshace (rollback). Ojo: por
  defecto **solo se deshace con `RuntimeException`** (las excepciones comprobadas confirman
  igualmente). Hay una excepción curiosa en `verify`: ver el comentario de
  `AuthService.verify`.

## 2. Las tablas de B02

```text
users                                   pending_registrations
+--------------------------------+      +--------------------------------+
| id            bigserial  PK    |      | email         varchar(120) PK  |
| name          varchar(40)      |      | name          varchar(40)      |
| email         varchar(120) UQ  |      | password_hash varchar(100)     |
| password_hash varchar(100)     |      | code_hash     varchar(100)     |
| avatar_url    varchar(300)     |      | code_expires_at bigint         |
| created_at    bigint           |      | failed_attempts int            |
| updated_at    bigint           |      | last_sent_at  bigint           |
+--------------------------------+      | resend_count  int              |
                                        +--------------------------------+
                                                (se borra al confirmar el código:
                                                 los datos pasan a users)

No hay tabla `sessions`: el JWT no se guarda en el servidor, se valida con su firma.
```

- Un usuario puede tener varios JWT a la vez (varios móviles): no se guarda ninguno.
- Un correo puede tener **como mucho un** registro pendiente (su email es la PK).
- La cuenta no existe en `users` hasta que se acierta el código.
- `last_sent_at` y `resend_count` sirven para los límites de envío (§3.1 y §8).
- Una pendiente **agotada** (5 fallos, código caducado o más de 3 reenvíos) no se borra:
  queda en la tabla, responde `CODE_EXPIRED` y conserva `last_sent_at`. Las pendientes
  abandonadas tampoco se limpian: se quedan en la tabla (aceptado en este proyecto).
- Desde el despliegue (B08, 17/12/2026) **sí hay filas antiguas** en el servidor: las
  columnas nuevas admiten `null` o llevan valor por defecto (ver §9.1). La BD local se
  puede seguir recreando con `docker compose down -v`.

## 3. Flujos paso a paso

### 3.1 Registro, parte 1: pedir el código

1. La app envía `POST /api/auth/register` con `{name, email, password}`.
2. `AuthController.register(...)` valida el JSON con `@Valid` (reglas en
   `RegisterRequest`) y llama a `AuthService.register(...)`.
3. `AuthService.register`:
   - usa el correo ya normalizado (`trim()` + minúsculas, lo hace el propio record);
   - si ya existe en `users` → 409 `EMAIL_TAKEN`;
   - busca el pendiente en `pending_registrations`; si existía y no han pasado 60 s desde
     el último correo → 429 `TOO_MANY_REQUESTS`; si han pasado, lo sustituye;
   - hashea la contraseña y el código con BCrypt, pone caducidad a 5 minutos, intentos y
     reenvíos a 0 y `last_sent_at` = ahora;
   - guarda la pendiente y llama a `EmailService.sendVerificationCode(...)`, que envía el
     correo por SMTP (en desarrollo lo recibe Mailpit).
4. Responde **202** con `{"message":"Te hemos enviado un código a tu correo"}`. La cuenta
   **todavía no existe**.

### 3.2 Registro, parte 2: confirmar el código

1. La app envía `POST /api/auth/register/verify` con `{email, code, password}` (la misma
   contraseña del paso 1; la app la tiene en memoria, no la guarda).
2. `AuthController.verify(...)` → `AuthService.verify(...)` (transacción con
   `noRollbackFor = ApiException.class`).
3. El servicio:
   - si no hay pendiente, ha caducado o ya hay 5 fallos → 400 `CODE_EXPIRED` (la pendiente
     **no** se borra: queda agotada);
   - si el código no coincide → suma un intento (y lo guarda), y responde 400
     `WRONG_CODE` con los intentos que quedan; el 5.º fallo la deja agotada (sin borrarla);
   - si el código coincide pero la contraseña **no** es la de la pendiente → borra la
     pendiente y 400 `REGISTRATION_MISMATCH` (ver §8, secuestro previo de la cuenta);
   - si todo coincide → crea el `User` en `users` con `saveAndFlush` (si dos `verify`
     chocan con el UNIQUE del correo, se traduce a 409 `EMAIL_TAKEN`), borra la pendiente,
     firma un **JWT** con `JwtService` y responde **201** con `{token, user}`.
4. A partir de aquí la app está autenticada: guarda el JWT y lo manda en cada petición.

**Reenviar el código** (`POST /api/auth/register/resend` con `{email}`): genera un código
nuevo (5 minutos) y lo envía, pero como máximo 3 veces (el 4.º deja la pendiente agotada:
400 `CODE_EXPIRED`), con 60 s entre correos (si no, 429) y **sin** devolver los intentos
fallidos ya gastados.

> Ojo con la transacción: guardar el intento fallido y lanzar la excepción en el mismo
> método haría rollback y el intento se perdería. Por eso `verify` lleva
> `@Transactional(noRollbackFor = ApiException.class)`: los errores previstos **confirman**
> lo que se guardó antes de lanzarlos.

### 3.3 Login

1. `POST /api/auth/login` con `{email, password}`.
2. `AuthController.login(...)` → `AuthService.login(...)`.
3. El servicio busca al usuario con `userRepository.findByEmail(...)` y compara la
   contraseña con `passwordEncoder.matches(password, hash)`. Si el correo no existe,
   compara contra `dummyHash` para tardar lo mismo (ataque de tiempo, §1).
4. Si algo no cuadra, responde **401 `BAD_CREDENTIALS`** (mismo error para correo
   inexistente y contraseña mala: así no se puede averiguar qué correos están registrados).
5. Si va bien, firma un **JWT** con `JwtService.generateToken` y responde **200** con
   `{token, user}`.

### 3.4 Petición autenticada: `GET /api/me`

1. La app envía la cabecera `Authorization: Bearer <jwt>`.
2. Antes del controlador, la cadena de filtros de Spring Security (configurada en
   `SecurityConfig`):
   - comprueba que la ruta no es pública (no lo es);
   - valida con el `JwtDecoder` la firma HS256 y los datos: `iss` = `clearaccounts`,
     `exp` presente y no pasado, y `sub` presente y numérico;
   - si falta, está manipulado, ha caducado o sus datos no cuadran, escribe el 401 JSON
     (lambda de `SecurityConfig`) y no sigue;
   - si es válido, guarda la identidad en el `SecurityContext`.
3. `UserController.me(@AuthenticationPrincipal Jwt jwt)` saca el id con
   `CurrentUser.id(jwt)` y llama a `UserService.getById(...)`. Si el usuario del token ya
   no existe, responde 401.
4. Responde **200** con el `UserDto` (`id, name, email, avatarUrl, updatedAt`).

### 3.5 Logout

1. `POST /api/auth/logout` con la cabecera del JWT (la ruta está protegida).
2. `AuthController.logout()` **no hace nada en el servidor**: con JWT no hay sesión que
   borrar. Responde **204**.
3. La app debe borrar el token de su almacenamiento. Limitación: el token seguiría siendo
   válido hasta su `exp` (30 días) si alguien lo hubiera copiado. La alternativa (lista
   negra de tokens) no se hace en este proyecto.

## 4. Orden recomendado para leer los archivos

1. `common/HealthController.java` y `ClearAccountsBackendApplication.java`: lo más simple,
   para ver cómo Spring atiende una petición (y cómo el arranque comprueba que existen
   `DB_PASSWORD` y `JWT_SECRET`).
2. `user/User.java`, `user/UserRepository.java`, `user/UserDto.java`: una entidad, un
   repositorio y un DTO.
3. `auth/PendingRegistration.java` + su repositorio: la tabla de registros a medias.
4. `auth/RegisterRequest.java`, `VerifyRequest.java`, `LoginRequest.java`: las reglas de
   validación de entrada y las respuestas `AuthResponse` / `MessageResponse`.
5. `mail/EmailService.java`: el envío del correo (el código aleatorio se genera dentro de
   `AuthService`, con `SecureRandom`).
6. `auth/AuthService.java`: **el corazón**; léelo con los flujos de §3 al lado.
7. `auth/AuthController.java`: cómo se conecta el HTTP con el servicio.
8. **Login**, en este orden: `AuthController.login` → `AuthService.login` →
   `UserRepository.findByEmail` → `passwordEncoder.matches` / `dummyHash` →
   `JwtService.generateToken`.
9. `auth/JwtService.java`: cómo se firma un JWT (claims y HS256). Después,
   `security/SecurityConfig.java` (qué rutas son públicas, cómo se valida el token con
   `iss`/`exp`/`sub` y las lambdas que escriben los 401/403 en JSON).
10. `common/CurrentUser.java`, `common/Emails.java` y `user/UserController.java` +
    `user/UserService.java`: `/api/me` con `@AuthenticationPrincipal Jwt` y
    `CurrentUser.id(jwt)`.
11. `common/ApiException.java`, `ErrorResponse.java` y `GlobalExceptionHandler.java`: cómo
    se convierten los errores en JSON (incluido el 409 `CONFLICT` genérico).
12. Tests: `backend/src/test/java/.../auth/AuthServiceTest.java`, `JwtServiceTest.java`,
    `AuthControllerTest.java` y `security/JwtDecoderValidationTest.java`.

## 5. Cómo probarlo todo

### 5.1 Arrancar

**Solo la primera vez**: crea tu `backend/.env` (no se sube a git) y rellena los dos
secretos. El repositorio es público, así que `application.yml` ya **no** trae contraseña
de la base de datos ni clave de los JWT por defecto.

```powershell
cd backend
Copy-Item .env.example .env
# Genera una clave aleatoria de 48 bytes para JWT_SECRET y cópiala en .env:
$bytes = New-Object byte[] 48
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
[Convert]::ToBase64String($bytes)
# Abre .env y escribe DB_PASSWORD=<una contraseña> y JWT_SECRET=<la clave de arriba>
```

> Si ya tenías la base de datos creada con la contraseña antigua (`clearaccounts`), pon esa
> misma en `DB_PASSWORD`: PostgreSQL solo la lee la primera vez que crea el volumen.

**Cada vez**:

```powershell
cd backend
docker compose up -d postgres mailpit   # PostgreSQL (5432) y Mailpit (1025 SMTP, 8025 web)
.\mvnw.cmd spring-boot:run              # deja esta ventana abierta
```

Comprueba que responde: `curl.exe http://localhost:8080/api/health` →
`{"status":"ok"}`.

El archivo `.env` lo leen los dos: `docker compose` (para crear PostgreSQL) y el backend
(gracias a `spring.config.import` en `application.yml`). Por eso hay que arrancar el
backend **desde la carpeta `backend/`**. Si falta alguna de las dos variables, no arranca
ninguno: `docker compose` dice `Define DB_PASSWORD en backend/.env` y el backend dice
`Faltan variables obligatorias: [...]`. En el servidor (B08) no hay `.env`: se definen como
variables de entorno.

### 5.2 Comillas del JSON en PowerShell

`curl.exe` es el `curl` de verdad (en PowerShell, `curl` a secas es un alias de
`Invoke-WebRequest` y **no** acepta las mismas opciones). El problema típico es que
PowerShell 5.1 se "come" las comillas dobles del JSON. La forma fiable es guardar el JSON
en un archivo y usar `--data-binary "@archivo.json"`:

```powershell
Set-Content -Path "$env:TEMP\register.json" -Encoding UTF8 `
  -Value '{"name":"Ana","email":"ana@example.com","password":"12345678"}'

curl.exe -s -X POST http://localhost:8080/api/auth/register `
  -H "Content-Type: application/json" --data-binary "@$env:TEMP\register.json"
```

(En PowerShell 7 suele funcionar también `--data-binary '{"name":"Ana",...}'`; el archivo
es lo que funciona siempre. `-s` oculta la barra de progreso.)

### 5.3 Recorrer el flujo

```powershell
# 1) Registro → 202 y correo con el código
curl.exe -s -X POST http://localhost:8080/api/auth/register -H "Content-Type: application/json" `
  --data-binary "@$env:TEMP\register.json"

# 2) Lee el código: abre http://localhost:8025 o pregunta a la API de Mailpit
$msgs = curl.exe -s http://localhost:8025/api/v1/messages | ConvertFrom-Json
$id   = ($msgs.messages | Where-Object { $_.To[0].Address -eq 'ana@example.com' } | Select-Object -First 1).ID
(curl.exe -s "http://localhost:8025/api/v1/message/$id" | ConvertFrom-Json).Text

# 3) Verificación → 201 con el JWT (con la MISMA contraseña del registro)
Set-Content -Path "$env:TEMP\verify.json" -Encoding UTF8 `
  -Value '{"email":"ana@example.com","code":"123456","password":"12345678"}'
curl.exe -s -X POST http://localhost:8080/api/auth/register/verify -H "Content-Type: application/json" `
  --data-binary "@$env:TEMP\verify.json"

# 3b) Ver qué lleva dentro el JWT (el payload). Solo se LEE; no se puede modificar.
#     Ojo: nunca pegues un token real de producción en webs de terceros.
$token  = "eyJhbGciOiJIUzI1NiJ9.eyJpc3MiOi......"
$partes = $token.Split('.')
$b64    = $partes[1].Replace('-','+').Replace('_','/')
switch ($b64.Length % 4) { 2 { $b64 += '==' } 3 { $b64 += '=' } }
[Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($b64))
# -> {"iss":"clearaccounts","sub":"4","exp":1799102860,"iat":1796510860,"email":"ana@example.com"}

# 4) Petición autenticada (sustituye <token>)
curl.exe -s http://localhost:8080/api/me -H "Authorization: Bearer <token>"

# 5) Login y logout
curl.exe -s -X POST http://localhost:8080/api/auth/login -H "Content-Type: application/json" `
  --data-binary "@$env:TEMP\login.json"
curl.exe -s -o NUL -w "%{http_code}`n" -X POST http://localhost:8080/api/auth/logout `
  -H "Authorization: Bearer <token>"
```

### 5.4 Ver la base de datos

```powershell
docker exec -it clearaccounts-postgres psql -U clearaccounts -c "select * from users;"
docker exec -it clearaccounts-postgres psql -U clearaccounts -c "select * from pending_registrations;"
# Demostrar que la contraseña está hasheada (no se ve en claro):
docker exec -it clearaccounts-postgres psql -U clearaccounts `
  -c "select id,name,email,left(password_hash,7) from users;"
```

Si cambia la forma de una entidad y la base de datos local se queja (`ddl-auto=update`
solo añade, nunca borra ni cambia columnas), recrea la BD local: `docker compose down -v`
y `docker compose up -d` (borra los datos de prueba). **En el servidor no se puede hacer
eso** (tiene datos reales): ver §9.1 antes de cambiar una entidad.

Borrar un usuario de prueba:

```powershell
docker exec clearaccounts-postgres psql -U clearaccounts -d clearaccounts `
  -c "delete from users where email='ana@example.com';"
```

### 5.5 Tests

```powershell
.\mvnw.cmd test
```

No necesitan base de datos, Docker ni `.env`: `AuthServiceTest` usa Mockito,
`JwtServiceTest` y `JwtDecoderValidationTest` crean el servicio y el verificador a mano y
`AuthControllerTest` usa `@WebMvcTest` con la seguridad real (sin PostgreSQL). Las claves falsas que puedan necesitar están en
`src/test/resources/application.properties`.

## 6. Probar la API con Swagger (Swagger UI)

Swagger UI es una página que el propio backend genera a partir de los controladores y deja
lanzar las peticiones desde el navegador, sin escribir `curl`. No es otra API: es la misma,
con un formulario delante. Sirve para el mismo flujo de registro que la sección 5.3, pero
con botones.

1. Arranca el backend como en 5.1 y abre <http://localhost:8080/swagger-ui.html>. Verás los
   grupos de **todos los controladores**: Estado, Autenticación, Usuario, Categorías, Gastos,
   Grupos, Liquidaciones, Sincronización e Imágenes.
2. Despliega `POST /api/auth/register` → **Try it out**, escribe el JSON y **Execute**.
   Responde **202**. El código de 6 dígitos llega a Mailpit: <http://localhost:8025>.
3. Despliega `POST /api/auth/register/verify`, pon el correo, el código y la misma
   contraseña del paso 2 y **Execute**.
   Responde **201** con `{"token": "...", "user": {...}}`.
4. **Copia el valor de `token`** (solo el texto, sin las comillas).
5. Pulsa el botón **Authorize** (arriba a la derecha), pega el token **sin** la palabra
   `Bearer` (Swagger la añade) y acepta. A partir de ahí, los endpoints con candado llevan
   `Authorization: Bearer <token>`.
6. Prueba `GET /api/me` (debe dar **200** con tus datos) y `POST /api/auth/logout` (**204**).
   Para comprobar que el candado funciona, pulsa **Authorize → Logout** y repite `/api/me`:
   dará **401** `UNAUTHORIZED`. Con el mismo botón **Authorize** puedes probar el resto de
   endpoints del contrato (categorías, gastos, grupos, liquidaciones, `GET /api/sync`).

> ⚠️ **El token que pegas en Swagger es un secreto.** Quien lo tenga puede actuar como tú
> hasta que caduque (30 días). No lo compartas, no lo subas a git y no lo pegues en webs de
> terceros. `persist-authorization` está activado: el navegador lo recuerda al recargar, así
> que en un ordenador compartido usa **Authorize → Logout** al terminar.

La página se genera **del código**: si un endpoint cambia, se actualiza sola al reiniciar.
El **contrato** de verdad sigue siendo
[`modelo-datos-y-api.md`](modelo-datos-y-api.md): si Swagger y ese documento no coinciden,
manda el documento y se corrige el código. El JSON de OpenAPI está en
<http://localhost:8080/v3/api-docs> (útil para Postman o para revisar el contrato). En el
servidor de despliegue (B08) se puede apagar con `SWAGGER_ENABLED=false`; entonces esas
rutas responden 404.

## 7. Errores típicos y qué significan

| Lo que ves | Qué significa | Qué hacer |
|---|---|---|
| `Connection refused` en curl | El backend no está arrancado o no está en el 8080 | `docker compose up -d` (o `.\mvnw.cmd spring-boot:run` si desarrollas con Maven) |
| `curl: (6) Could not resolve host` | URL mal escrita | Revisa `http://localhost:8080/...` |
| El servidor no arranca: `Connection to localhost:5432 refused` | PostgreSQL apagado | `docker compose up -d` |
| El servidor no arranca: `Faltan variables obligatorias: [DB_PASSWORD, JWT_SECRET]` | No hay `backend/.env`, está incompleto o arrancaste desde otra carpeta | §5.1: crea `.env` y arranca desde `backend/` |
| El servidor no arranca: `password authentication failed` | `DB_PASSWORD` no es la contraseña con la que se creó el volumen de PostgreSQL | Pon la de antes en `.env` (o `docker compose down -v`, que borra los datos) |
| Mailpit vacío | No se ha llamado a `/register` o el correo es otro | Mira `pending_registrations` y la dirección destinataria en Mailpit |
| 400 `VALIDATION_ERROR` | Falta un campo o no cumple las reglas (el `message` dice cuál) | Revisa el JSON: nombre 2–40, correo válido, contraseña 8–72 caracteres y como mucho 72 bytes (la ñ y las tildes cuentan 2) |
| 409 `EMAIL_TAKEN` | Ese correo ya tiene cuenta | Inicia sesión o usa otro correo |
| 400 `WRONG_CODE` | Código incorrecto; el `message` dice los intentos que quedan | Copia el código exacto del correo |
| 400 `CODE_EXPIRED` | No hay registro pendiente, pasaron 5 minutos, se agotaron los 5 intentos o se pidieron más de 3 reenvíos | Vuelve a llamar a `/register` (si hace menos de 60 s del último correo, 429: espera) |
| 409 `CONFLICT` | Choque genérico con la base de datos que ningún servicio ha traducido a un error propio | Mira el `message` y la consola del backend |
| 400 `REGISTRATION_MISMATCH` | El código era bueno pero la contraseña no es la del registro (la pendiente se ha borrado) | Vuelve a registrarte y manda en `verify` la misma contraseña |
| 429 `TOO_MANY_REQUESTS` | Pediste otro código al mismo correo hace menos de 60 s | Espera los segundos que dice el `message` |
| 415 `UNSUPPORTED_MEDIA_TYPE` | El cuerpo no va como JSON | Añade `-H "Content-Type: application/json"` |
| 401 `BAD_CREDENTIALS` | Correo inexistente **o** contraseña mal (a propósito no se distingue) | Revisa ambos |
| 401 `UNAUTHORIZED` | Falta la cabecera, el JWT está manipulado, ha caducado o sus datos no cuadran (`iss`, `exp`, `sub`) | Manda `Authorization: Bearer <jwt>` con un token vivo; si caducó, vuelve a iniciar sesión |
| 403 `FORBIDDEN` | Autenticado pero sin permiso (regla general de seguridad) | Revisa que tu usuario pueda hacer esa operación |
| 405 `METHOD_NOT_ALLOWED` | Método HTTP incorrecto (p. ej. `GET` a una ruta que es `POST`) | Usa el método del contrato |
| 500 `INTERNAL_ERROR` | Fallo inesperado (por ejemplo, Mailpit apagado al enviar el código) | Mira la consola del backend |

Recuerda: en los logs **nunca** aparecen contraseñas, códigos ni tokens.

## 8. Defensas de seguridad del registro, el login y el JWT (B02.5)

Cada defensa existe por un ataque concreto. Explicado sin jerga:

| Ataque | Cómo funcionaría | Defensa (y dónde está) |
|---|---|---|
| **Secuestro previo de la cuenta** | Ana se registra. Un atacante que conoce su correo se registra con ese mismo correo y **su** contraseña: como `/register` sustituye la pendiente, ahora guarda la contraseña del atacante. A Ana le llega el código, lo escribe... y la cuenta se crea con la contraseña del atacante, que ya puede entrar y ver todo lo que Ana apunte. | `verify` pide también la contraseña y la compara con la de la pendiente. Si no coincide: 400 `REGISTRATION_MISMATCH` y se borra la pendiente para que Ana se registre limpia (`AuthService.verify`). El código prueba que eres dueño del correo; la contraseña, que eres quien hizo **este** registro. |
| **Bombardear un buzón** | Llamar a `/register` o `/resend` en bucle con el correo de otra persona: nuestro servidor le enviaría cientos de correos. | 60 s entre dos correos al mismo destinatario (429 `TOO_MANY_REQUESTS`) y máximo 3 reenvíos por registro (`AuthService.checkResendCooldown` y `resend`). Sin librerías: basta con `last_sent_at` y `resend_count` en la fila. |
| **Adivinar el código** | Hay 1 000 000 de códigos. Con 5 intentos por código la probabilidad es mínima, pero si «reenviar» devolviera los intentos, bastaría con pedir códigos para probar sin límite. | `resend` **no** reinicia `failed_attempts`. |
| **Leer la clave del repositorio** | El repo es público. Si `application.yml` trae una clave de JWT o una contraseña de la base de datos por defecto, cualquiera la lee y, con la clave, **fabrica tokens** de cualquier usuario. | Sin valores por defecto: los secretos van en `backend/.env` (ignorado por git) o en variables de entorno; si faltan, el backend no arranca (`ClearAccountsBackendApplication`). |
| **Tokens con datos raros** | Un token bien firmado pero con otro emisor, sin caducidad (valdría para siempre) o con `sub = "abc"` (el controlador hace `Long.parseLong` y daba 500). | El `JwtDecoder` comprueba `iss`, que `exp` exista y que `sub` sea un número (`SecurityConfig.jwtDecoder`). Cualquier fallo → 401. |
| **Contraseñas de más de 72 bytes** | BCrypt solo admite 72 bytes; en UTF-8 la ñ o una tilde ocupan 2. 72 «ñ» pasan `@Size(max = 72)` pero son 144 bytes: BCrypt lanzaba un error y el usuario veía un 500. | `@AssertTrue` que cuenta bytes en `RegisterRequest` y `VerifyRequest` → 400 `VALIDATION_ERROR` con un mensaje claro. |
| **Dos `verify` a la vez** | Las dos comprueban que el correo está libre antes de que ninguna guarde; la segunda choca con el UNIQUE de `users.email` y daba 500. | `saveAndFlush` hace que el choque salte dentro de `verify`, y `GlobalExceptionHandler` lo convierte en 409 `EMAIL_TAKEN`. |
| **Saltarse los límites borrando la fila** | Si la pendiente se borraba al 5.º fallo, al caducar o al pasar de 3 reenvíos, un `/register` inmediato la recreaba con intentos y reenvíos a 0 y **sin** espera de 60 s: se podía seguir probando códigos y enviando correos sin límite. | La pendiente **no se borra**: queda «agotada» (responde `CODE_EXPIRED`) y conserva `last_sent_at`, así que un `/register` inmediato da 429. Solo se borra al crear la cuenta y con `REGISTRATION_MISMATCH` (`AuthService`). |
| **Cuerpo que no es JSON** | `Content-Type: text/plain` en el login daba 500 («error interno»), que no es verdad. | 415 `UNSUPPORTED_MEDIA_TYPE` en `GlobalExceptionHandler` (y 400 para parámetros de URL de tipo incorrecto o que faltan). |

### Pruebas de seguridad realizadas (2026-12-06)

Contra el backend real (PostgreSQL + Mailpit en Docker, puerto 8080). La columna «Antes»
sale del código anterior (B02) y del comportamiento de las librerías, no de volver a
ejecutar la versión vieja.

| Ataque | Antes | Ahora |
|---|---|---|
| Secuestro: el atacante sustituye la pendiente y la víctima verifica con su contraseña | 201: cuenta creada con la contraseña del atacante | 400 `REGISTRATION_MISMATCH`; la víctima se registra de nuevo → 201; login con su contraseña 200, con la del atacante 401 |
| Segundo `/register` al mismo correo antes de 60 s | 202 y otro correo (sin límite) | 429 «Espera 60 segundos antes de pedir otro código» |
| 4 códigos fallidos y `resend` | `resend` devolvía los 5 intentos | `resend` 202, pero el siguiente fallo agota los intentos (`CODE_EXPIRED`); un `resend` inmediato → 429 |
| `/register` con una contraseña de 72 «ñ» | 500 (BCrypt: «password cannot be more than 72 bytes») | 400 `VALIDATION_ERROR` |
| Token firmado con la clave de `.env` y `sub` «abc» | 500 (`Long.parseLong`) | 401 |
| Token firmado sin `sub`, con `iss` «otro» o sin `exp` | aceptado (o 500 sin `sub`) | 401 |
| Token firmado con la antigua clave por defecto del repositorio | 200 si el servidor usaba la clave por defecto | 401 |
| Arrancar el backend sin `.env` ni `JWT_SECRET` | arrancaba con la clave por defecto | no arranca: `Faltan variables obligatorias: [DB_PASSWORD, JWT_SECRET]...` |
| `POST /api/auth/login` con `Content-Type: text/plain` | 500 `INTERNAL_ERROR` | 415 `UNSUPPORTED_MEDIA_TYPE` |

**Bypass corregido en B02.6** (comprobado contra el backend real):

| Ataque | Antes | Ahora |
|---|---|---|
| `/register`, 5 `verify` malos y otro `/register` inmediato | los 5 fallos borraban la fila y el `/register` daba 202 con otro correo y los intentos a 0 | 429 `TOO_MANY_REQUESTS`; solo hay 1 correo en Mailpit y `verify` responde `CODE_EXPIRED` |

**Límites aceptados** (decisiones conscientes, no olvidos):

- `/register` responde 409 `EMAIL_TAKEN` si el correo ya tiene cuenta, así que **revela si
  un correo existe**. Se acepta porque la app necesita decirle al usuario que ya tiene
  cuenta; el login, en cambio, no lo revela (§1, ataque de tiempo).
- Las pendientes abandonadas (el usuario nunca confirma el código) **se quedan en la tabla**
  `pending_registrations`: no hay tarea de limpieza.

El login con 72 «ñ» no necesitaba cambios: BCrypt no lanza error al **comparar** (devuelve
«no coincide»), así que responde 401 `BAD_CREDENTIALS`.

## 9. Despliegue en el servidor (B08)

**Desplegado el 17/12/2026** con `backend/docker-compose.prod.yml`. **La app apunta al
servidor por defecto** (`clearaccounts.backend=prod` en `local.properties`); para usar el
backend local, `clearaccounts.backend=local`. Esta sección explica cómo está montado.

**Arquitectura:**

```text
App Android → Cloudflare (CNAME con proxy, HTTPS) → Cloudflare Tunnel "homelab"
           → Nginx en Docker (certificado wildcard *.marcoszhou.dev)
           → contenedor clearaccounts-backend:8080 (red externa "proxy")
```

- **URL pública**: <https://api-clearaccounts.marcoszhou.dev>.
- **Carpeta en el servidor**: `/home/marcos/apps/web/clearaccounts`.
- **Red `proxy`**: es externa y la comparte con Nginx. El backend se conecta a ella y
  **no publica** ningún puerto en el host (el 8080 del servidor está ocupado). Nginx le
  llega por el nombre del contenedor `clearaccounts-backend:8080`.
- **Datos**: PostgreSQL en el volumen `pgdata` y las imágenes subidas en el volumen
  `uploads` montado en `/app/uploads` (`APP_UPLOAD_DIR=/app/uploads`).
- **Correo**: SMTP de Gmail con autenticación (`MAIL_SMTP_AUTH=true`) y SSL en el puerto
  465 (`MAIL_SMTP_SSL=true`). La contraseña es una **contraseña de aplicación** de
  Google (ver `backend/.env.example`), no la de la cuenta; `MAIL_FROM` es la misma cuenta
  de Gmail. En local se sigue usando Mailpit sin autenticación: las variables nuevas de
  `application.yml` tienen por defecto `false`/vacío y no cambian nada.
- **Swagger apagado**: el compose de producción fija `SWAGGER_ENABLED=false`, así que
  `/swagger-ui.html` y `/v3/api-docs` responden 404.
- **Secretos**: en el servidor van en el `.env` de `backend/` (permisos 600, no se sube a git).
- **Configuración fuera del repo** (hecha el 17/12): `~/infra/web/nginx/conf.d/clearaccounts.conf`
  (server block con el certificado wildcard, `client_max_body_size 8m` para las fotos y
  `proxy_pass` al contenedor), regla `api-clearaccounts.marcoszhou.dev → https://nginx:443`
  en el túnel, CNAME con proxy en Cloudflare y rewrite en AdGuard para la LAN.
- **Probado**: `/api/health` → 200 desde un móvil con datos móviles (fuera de la LAN),
  imágenes de categorías, Swagger → 404 y registro → 202 sin errores de SMTP. La app
  instalada en un móvil real ya sincroniza (`GET /api/sync` → 200) y se une a grupos
  (`POST /api/groups/join` → 200) contra el servidor (logs de Nginx, 17/12). Falta confirmar
  que el correo llega y probar la subida de fotos.

**Comandos en el servidor** (desde la carpeta del proyecto):

```bash
git pull
cd backend
docker compose -f docker-compose.prod.yml up -d --build
docker compose -f docker-compose.prod.yml logs -f backend
```

`docker compose up -d --build` reconstruye la imagen del backend tras el `git pull` y
arranca PostgreSQL y el backend con `restart: unless-stopped`; la primera vez tarda unos
minutos y luego los contenedores se levantan solos si el servidor se reinicia.

### 9.1 Cambiar el backend sin romper el servidor

Cualquiera del equipo puede cambiar el backend y probarlo **en su ordenador**; el servidor
solo cambia cuando Marcos despliega.

**Los dos modos usan el mismo código; solo cambia la configuración:**

| | Desarrollo (PC de cada uno) | Producción (servidor de Marcos) |
|---|---|---|
| Archivo | `docker-compose.yml` | `docker-compose.prod.yml` |
| Arranque | `docker compose up -d --build` | `docker compose -f docker-compose.prod.yml up -d --build` |
| URL | `http://localhost:8080` (emulador: `http://10.0.2.2:8080/`), con `clearaccounts.backend=local` | `https://api-clearaccounts.marcoszhou.dev` (por defecto, `clearaccounts.backend=prod`) |
| Correo | Mailpit (`http://localhost:8025`) | SMTP de Gmail (correo real) |
| Swagger | Encendido (`/swagger-ui.html`) | Apagado (404) |
| Imágenes subidas | Dentro del contenedor (se pierden al recrearlo) | Volumen `uploads` |
| Base de datos | Desechable (`docker compose down -v`) | **Datos reales: no se borra** |

**Flujo para cambiar el backend:**

1. En tu rama: cambia el código y arranca el backend local, ya sea con
   `docker compose up -d --build backend` o, para iterar más rápido, con
   `docker compose up -d postgres mailpit` y `.\mvnw.cmd spring-boot:run`.
2. Pon la app en modo local: `clearaccounts.backend=local` en `local.properties` (el
   emulador usa `http://10.0.2.2:8080/`; en un móvil por USB, `adb reverse tcp:8080 tcp:8080`
   y `clearaccounts.apiBaseUrl=http://localhost:8080/`) y recompila.
3. `.\mvnw.cmd test` en verde (la CI también lo ejecuta en cada PR).
4. Actualiza el contrato (`docs/modelo-datos-y-api.md`) si cambias un endpoint o un JSON, y
   abre el PR a `main`.
5. **Marcos despliega** tras el merge: en el servidor, `git pull` y
   `docker compose -f docker-compose.prod.yml up -d --build`. Nadie más tiene acceso por SSH.
El servidor sigue la rama `main`.

**Reglas para no romper el servidor:**

- **Columnas nuevas:** que admitan `null` (tipos objeto como `Long`, `Integer`, `Boolean` o
  `String`, sin `nullable = false`; los primitivos `long`/`boolean` se crean NOT NULL) o que
  tengan valor por defecto en la BD (`@Column(columnDefinition = "... default ...")`). Si
  no, el `ALTER TABLE` falla en una tabla con filas: Hibernate solo deja un aviso en el log,
  el backend arranca **sin esa columna** y fallan las peticiones que la usan. Tras desplegar,
  revisa `docker compose -f docker-compose.prod.yml logs backend | grep -i warn`.
- **No renombres, no borres ni cambies el tipo de columnas** en una entidad:
  `ddl-auto=update` no lo aplica en el servidor (la columna vieja se queda y la nueva sale
  vacía). Si de verdad hace falta, coméntalo con Marcos antes: requiere SQL a mano.
- **Variables de entorno nuevas:** añádelas con valor por defecto en `application.yml`, en
  `.env.example` y también en `docker-compose.prod.yml`; si solo están en el compose local,
  en el servidor faltarán.
- **No cambies el entorno por defecto de la app** (`prod` en `app/build.gradle.kts`) ni
  `network_security_config.xml` sin decidirlo con Marcos.
- Si quieres probar **la app contra el servidor** (no tu backend): deja
  `clearaccounts.backend=prod` (o no pongas nada) en tu `local.properties` y recompila.
  Recuerda que ahí los correos son reales.

## Historial de cambios

| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-05 | Primera versión (conceptos, tablas, flujos, lectura, pruebas y errores) | Marcos (con IA) |
| 2026-12-05 | Migración a Spring Security + JWT: cadena de filtros, `SecurityConfig`, `JwtService`, sin tabla `sessions` y logout sin efecto en el servidor | Marcos (con IA) |
| 2026-12-06 | §6 nueva «Probar la API con Swagger»: springdoc genera `/v3/api-docs` y `/swagger-ui.html`, registro → JWT → botón **Authorize** → `/api/me`; aviso de que el token es un secreto y `SWAGGER_ENABLED=false` en el servidor | Marcos (con IA) |
| 2026-12-06 | B02.5: arranque con `backend/.env` (sin secretos por defecto), `verify` con contraseña, límites de 60 s y 3 reenvíos, validación de `iss`/`exp`/`sub`, errores nuevos (`REGISTRATION_MISMATCH`, `TOO_MANY_REQUESTS`, `UNSUPPORTED_MEDIA_TYPE`), `TokenGenerator` → `VerificationCodeGenerator` y §8 nueva «Defensas de seguridad» con las pruebas realizadas | Marcos (con IA) |
| 2026-12-06 | «Arrancar el backend en otro ordenador»: el camino principal pasa a ser solo Docker Desktop + Git (`docker compose up -d --build`, sin Java); el arranque con `mvnw` pasa a «Para desarrollar el backend (Marcos)» | Marcos (con IA) |
| 2026-12-06 | B02.6: sección «Arrancar el backend en otro ordenador»; login con BCrypt a mano (sin `AuthenticationManager` ni `UserDetailsService`) con `dummyHash`; handlers 401/403 como lambdas de `SecurityConfig`; `CurrentUser`/`Emails`; la pendiente agotada ya no se borra (bypass de los límites corregido); glosario ampliado | Marcos (con IA) |
| 2026-12-17 | Estado hasta B07 (115 tests en verde; B03–B07 en el contrato); Swagger muestra todos los controladores; el arranque en local es ahora el camino normal para todo el equipo; despliegue B08 pendiente | Marcos (con IA) |
| 2026-12-17 | §9 nueva «Despliegue en el servidor (B08)»: `docker-compose.prod.yml`, SMTP de Gmail con autenticación, red `proxy`, volúmenes `pgdata`/`uploads`, Swagger apagado; la app sigue apuntando a local | Marcos (con IA) |
| 2026-12-17 | §9.1 nueva «Cambiar el backend sin romper el servidor»: desarrollo frente a producción, flujo de cambio y despliegue, reglas de columnas nuevas y variables de entorno; §2 y §5.4 al día con la regla de filas antiguas desde B08 | Marcos (con IA) |
| 2026-12-17 | §9/§9.1: la app apunta al servidor por defecto (`clearaccounts.backend=prod`; `local` para el backend del PC); el servidor sigue la rama `main` | Marcos (con IA) |
| 2026-12-17 | «Arrancar el backend en otro ordenador» ya no dice que no haya servidor (el local es para desarrollar; la app necesita `clearaccounts.backend=local`); §9: la app en un móvil real ya sincroniza y se une a grupos contra el servidor | Marcos (con IA) |
