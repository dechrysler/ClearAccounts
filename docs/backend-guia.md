# Guía del backend para quien empieza

Esta guía explica, desde cero, cómo funciona el backend de ClearAccounts (la carpeta
`backend/`). Está pensada para alguien que **nunca ha hecho un login** y tiene que poder
defender el código. No sustituye a la documentación del contrato
([`modelo-datos-y-api.md`](modelo-datos-y-api.md)): la complementa explicando **por qué** y
**en qué orden** leer el código.

> Estado: cubre lo hecho hasta **B02**, con la autenticación migrada a **Spring Security +
> JWT**: registro con código por correo, login, `GET /api/me` y logout (sin tabla de
> sesiones).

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
  solo ve lo que lanzan los controladores), sino `RestAuthenticationEntryPoint` y
  `RestAccessDeniedHandler`.
- **`SecurityContext`, `Authentication` y `@AuthenticationPrincipal`**: el
  `SecurityContext` es "quién ha hecho esta petición". Lo que hay dentro es un
  `Authentication` (autenticado o no) con un *principal* (el usuario). En `GET /api/me` el
  controlador lo recibe con `@AuthenticationPrincipal Jwt jwt` y saca el id de
  `jwt.getSubject()`.
- **`UserDetailsService`, `AuthenticationManager` y `DaoAuthenticationProvider`**: son las
  piezas del login. `DbUserDetailsService` busca al usuario por correo en nuestra tabla y
  devuelve un `UserDetails` (con el hash de la contraseña). `DaoAuthenticationProvider` lo
  compara con BCrypt. `AuthenticationManager` es la fachada que llama a todo lo anterior:
  `authenticate(correo, contraseña)` responde "autenticado" o lanza un error.
- **STATELESS y CSRF**: la seguridad es *sin estado* (el servidor no guarda sesión: cada
  petición se autentica con su JWT) y con CSRF desactivado, porque CSRF protege formularios
  que usan cookies de navegador y aquí no hay cookies.
- **Transacción**: un bloque de operaciones de base de datos que se guarda **entero o
  nada** (`@Transactional`). Si salta una excepción, se deshace (rollback). Hay una
  excepción curiosa en `verify`: ver el comentario de `AuthService.verify`.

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
| updated_at    bigint           |      | created_at    bigint           |
+--------------------------------+      | last_sent_at  bigint (null=0)  |
                                        | resend_count  int    (null=0)  |
                                        +--------------------------------+
                                                (se borra al confirmar el código:
                                                 los datos pasan a users)

No hay tabla `sessions`: el JWT no se guarda en el servidor, se valida con su firma.
```

- Un usuario puede tener varios JWT a la vez (varios móviles): no se guarda ninguno.
- Un correo puede tener **como mucho un** registro pendiente (su email es la PK).
- La cuenta no existe en `users` hasta que se acierta el código.
- `last_sent_at` y `resend_count` sirven para los límites de envío (§3.1 y §8). Admiten
  `null` porque `ddl-auto=update` las añadió a una tabla que ya tenía filas; `null` cuenta
  como 0.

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
   - si no hay pendiente, ha caducado o ya hay 5 fallos → borra la pendiente y 400
     `CODE_EXPIRED`;
   - si el código no coincide → suma un intento (y lo guarda), y responde 400
     `WRONG_CODE` con los intentos que quedan; al 5.º fallo borra la pendiente;
   - si el código coincide pero la contraseña **no** es la de la pendiente → borra la
     pendiente y 400 `REGISTRATION_MISMATCH` (ver §8, secuestro previo de la cuenta);
   - si todo coincide → crea el `User` en `users` con `saveAndFlush`, borra la pendiente,
     firma un **JWT** con `JwtService` y responde **201** con `{token, user}`.
4. A partir de aquí la app está autenticada: guarda el JWT y lo manda en cada petición.

**Reenviar el código** (`POST /api/auth/register/resend` con `{email}`): genera un código
nuevo (5 minutos) y lo envía, pero como máximo 3 veces (el 4.º borra la pendiente: 400
`CODE_EXPIRED`), con 60 s entre correos (si no, 429) y **sin** devolver los intentos
fallidos ya gastados.

> Ojo con la transacción: guardar el intento fallido y lanzar la excepción en el mismo
> método haría rollback y el intento se perdería. Por eso `verify` lleva
> `@Transactional(noRollbackFor = ApiException.class)`: los errores previstos **confirman**
> lo que se guardó antes de lanzarlos.

### 3.3 Login

1. `POST /api/auth/login` con `{email, password}`.
2. `AuthController.login(...)` → `AuthService.login(...)`.
3. El servicio llama a `authenticationManager.authenticate(...)`. Spring Security busca el
   usuario por correo (`DbUserDetailsService`), compara la contraseña con el hash BCrypt
   (`DaoAuthenticationProvider`) y lanza `BadCredentialsException` si algo no cuadra.
4. Si falla, el servicio responde **401 `BAD_CREDENTIALS`** (mismo error para correo
   inexistente y contraseña mala: así no se puede averiguar qué correos están registrados).
5. Si va bien, firma un **JWT** con `JwtService` y responde **200** con `{token, user}`.

### 3.4 Petición autenticada: `GET /api/me`

1. La app envía la cabecera `Authorization: Bearer <jwt>`.
2. Antes del controlador, la cadena de filtros de Spring Security (configurada en
   `SecurityConfig`):
   - comprueba que la ruta no es pública (no lo es);
   - valida con el `JwtDecoder` la firma HS256 y los datos: `iss` = `clearaccounts`,
     `exp` presente y no pasado, y `sub` presente y numérico;
   - si falta, está manipulado, ha caducado o sus datos no cuadran, escribe el 401 JSON con
     `RestAuthenticationEntryPoint` y no sigue;
   - si es válido, guarda la identidad en el `SecurityContext`.
3. `UserController.me(@AuthenticationPrincipal Jwt jwt)` lee el id de `jwt.getSubject()` y
   llama a `UserService.getById(...)`.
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
5. `auth/VerificationCodeGenerator.java` y `mail/EmailService.java`: las dos piezas "externas" del
   flujo (aleatoriedad de los códigos y correo).
6. `auth/AuthService.java`: **el corazón**; léelo con los flujos de §3 al lado.
7. `auth/AuthController.java`: cómo se conecta el HTTP con el servicio.
8. `auth/JwtService.java`: cómo se firma un JWT (claims y HS256). Después,
   `security/SecurityConfig.java` (qué rutas son públicas y cómo se valida el token:
   firma y claims `iss`/`exp`/`sub`),
   `security/DbUserDetailsService.java` + `AppUserDetails.java` (cómo se busca el usuario
   para el login) y los dos handlers de error JSON.
9. `user/UserController.java` + `user/UserService.java`: `/api/me` con
   `@AuthenticationPrincipal Jwt`.
10. `common/ApiException.java`, `ErrorResponse.java` y `GlobalExceptionHandler.java`: cómo
    se convierten los errores en JSON.
11. Tests: `backend/src/test/java/.../auth/AuthServiceTest.java`, `JwtServiceTest.java`,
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
docker compose up -d          # PostgreSQL (5432) y Mailpit (1025 SMTP, 8025 web)
.\mvnw.cmd spring-boot:run    # deja esta ventana abierta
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

Ya **no existe** la tabla `sessions`. Si en tu base de datos quedó la de la versión
anterior, `ddl-auto=update` no la borra (nunca elimina tablas). No molesta, pero se puede
quitar a mano (esto **no** lo ejecuta el agente; lo decide quien tenga la base de datos):

```powershell
docker exec clearaccounts-postgres psql -U clearaccounts -c "drop table if exists sessions;"
```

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
`AuthControllerTest`/`HealthControllerTest` usan `@WebMvcTest` con la seguridad real (sin
PostgreSQL). Las claves falsas que puedan necesitar están en
`src/test/resources/application.properties`.

## 6. Probar la API con Swagger (Swagger UI)

Swagger UI es una página que el propio backend genera a partir de los controladores y deja
lanzar las peticiones desde el navegador, sin escribir `curl`. No es otra API: es la misma,
con un formulario delante. Sirve para el mismo flujo de registro que la sección 5.3, pero
con botones.

1. Arranca el backend como en 5.1 y abre <http://localhost:8080/swagger-ui.html>. Verás los
   grupos **Estado**, **Autenticación** y **Usuario**.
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
   dará **401** `UNAUTHORIZED`.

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
| `Connection refused` en curl | El backend no está arrancado o no está en el 8080 | Arranca `.\mvnw.cmd spring-boot:run` |
| `curl: (6) Could not resolve host` | URL mal escrita | Revisa `http://localhost:8080/...` |
| El servidor no arranca: `Connection to localhost:5432 refused` | PostgreSQL apagado | `docker compose up -d` |
| El servidor no arranca: `Faltan variables obligatorias: [DB_PASSWORD, JWT_SECRET]` | No hay `backend/.env`, está incompleto o arrancaste desde otra carpeta | §5.1: crea `.env` y arranca desde `backend/` |
| El servidor no arranca: `password authentication failed` | `DB_PASSWORD` no es la contraseña con la que se creó el volumen de PostgreSQL | Pon la de antes en `.env` (o `docker compose down -v`, que borra los datos) |
| Mailpit vacío | No se ha llamado a `/register` o el correo es otro | Mira `pending_registrations` y la dirección destinataria en Mailpit |
| 400 `VALIDATION_ERROR` | Falta un campo o no cumple las reglas (el `message` dice cuál) | Revisa el JSON: nombre 2–40, correo válido, contraseña 8–72 caracteres y como mucho 72 bytes (la ñ y las tildes cuentan 2) |
| 409 `EMAIL_TAKEN` | Ese correo ya tiene cuenta | Inicia sesión o usa otro correo |
| 400 `WRONG_CODE` | Código incorrecto; el `message` dice los intentos que quedan | Copia el código exacto del correo |
| 400 `CODE_EXPIRED` | No hay registro pendiente, pasaron 5 minutos, se agotaron los 5 intentos o se pidieron más de 3 reenvíos | Vuelve a llamar a `/register` (o a `/register/resend` si aún quedan reenvíos) |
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

El login con 72 «ñ» no necesitaba cambios: BCrypt no lanza error al **comparar** (devuelve
«no coincide»), así que responde 401 `BAD_CREDENTIALS`.

## Historial de cambios

| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-05 | Primera versión (conceptos, tablas, flujos, lectura, pruebas y errores) | Marcos (con IA) |
| 2026-12-05 | Migración a Spring Security + JWT: cadena de filtros, `SecurityConfig`, `JwtService`, sin tabla `sessions` y logout sin efecto en el servidor | Marcos (con IA) |
| 2026-12-06 | §6 nueva «Probar la API con Swagger»: springdoc genera `/v3/api-docs` y `/swagger-ui.html`, registro → JWT → botón **Authorize** → `/api/me`; aviso de que el token es un secreto y `SWAGGER_ENABLED=false` en el servidor | Marcos (con IA) |
| 2026-12-06 | B02.5: arranque con `backend/.env` (sin secretos por defecto), `verify` con contraseña, límites de 60 s y 3 reenvíos, validación de `iss`/`exp`/`sub`, errores nuevos (`REGISTRATION_MISMATCH`, `TOO_MANY_REQUESTS`, `UNSUPPORTED_MEDIA_TYPE`), `TokenGenerator` → `VerificationCodeGenerator` y §8 nueva «Defensas de seguridad» con las pruebas realizadas | Marcos (con IA) |
