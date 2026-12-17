# Modelo de datos y API — ClearAccounts

> **Documento vivo y contrato** entre el backend (Marcos) y la app. Si el backend cambia un campo o un endpoint, se cambia aquí **en el mismo commit** y se avisa al equipo, porque el `ApiService` y los modelos de la app dependen de esto. Ver el [historial](#9-historial-de-cambios).

## 1. Convenciones

- JSON con nombres en `camelCase`; tablas y columnas en `snake_case`.
- Ids: enteros (`long`) generados por el servidor.
- Dinero: céntimos en `long` (`amountCents`). Porcentajes en puntos básicos (`percentBp`, 100 % = 10000).
- Fecha de un gasto o de una liquidación: texto `"yyyy-MM-dd"`.
- Marcas de tiempo (`createdAt`, `updatedAt`, `serverTime`…): milisegundos desde 1970 (UTC), **siempre con el reloj del servidor**.
- Enumeraciones: texto en mayúsculas.
- Imágenes: **rutas relativas** al servidor (`images/9b…e2.jpg`). La app les pone delante `BuildConfig.API_BASE_URL`.
- Borrado lógico: lo que se sincroniza lleva `updatedAt` y `deleted`. Borrar = `deleted: true`, para que el borrado llegue a los demás móviles.
- Autenticación: cabecera `Authorization: Bearer <token>` en todo `/api/**`, salvo registro, login y health. El token es un **JWT** firmado con HS256 que **caduca a los 30 días**: si falta, está manipulado o ha caducado, el servidor responde 401 y la app vuelve al login.

| Enum | Valores |
|---|---|
| `GroupType` | `TRIP`, `COUPLE`, `HOME`, `FRIENDS`, `OTHER` |
| `PaymentMethod` | `CASH`, `CARD`, `BIZUM`, `TRANSFER`, `OTHER` |
| `SplitType` | `EQUAL`, `EXACT`, `PERCENT` |

## 2. Entidades (PostgreSQL)

> `GROUP` es palabra reservada de SQL: la tabla de grupos se llama `expense_groups`.

**users**

| Columna | Tipo | Notas |
|---|---|---|
| id | bigserial PK | |
| name | varchar(40) | obligatorio |
| email | varchar(120) | único, guardado en minúsculas |
| password_hash | varchar(100) | BCrypt. **Nunca** sale del servidor |
| avatar_url | varchar(300) | ruta relativa o null |
| created_at, updated_at | bigint | ms |

**pending_registrations** (solo servidor; registros a medias: el usuario **no** existe en `users` hasta que confirma el código que recibe por correo)

| Columna | Tipo | Notas |
|---|---|---|
| email | varchar(120) PK | correo en minúsculas; solo puede haber uno pendiente por correo |
| name | varchar(40) | nombre elegido |
| password_hash | varchar(100) | BCrypt. **Nunca** sale del servidor |
| code_hash | varchar(100) | BCrypt del código de 6 dígitos |
| code_expires_at | bigint | ms; el código caduca a los 5 minutos |
| failed_attempts | int | intentos fallidos; al 5.º el registro queda «agotado» (no se borra: sigue ahí con su `last_sent_at`, así que un `register` inmediato da 429). Reenviar el código **no** los reinicia |
| last_sent_at | bigint | ms del último correo con código; hacen falta 60 s para enviar otro |
| resend_count | int | reenvíos hechos; como máximo 3 (el 4.º deja el registro «agotado») |

Un registro pendiente «agotado» (5 fallos, código caducado o más de 3 reenvíos) responde `CODE_EXPIRED` y solo se sustituye con un `register` nuevo cuando han pasado los 60 s. Se borra al crear la cuenta y con `REGISTRATION_MISMATCH`; los abandonados se quedan en la tabla.

**categories** (fijas; se crean al arrancar el servidor)

| Columna | Tipo | Notas |
|---|---|---|
| id | bigserial PK | |
| name | varchar(40) | |
| icon_url | varchar(300) | ruta relativa |
| color_hex | char(7) | `#RRGGBB` |
| sort_order | int | orden en los desplegables |

**expense_groups**

| Columna | Tipo | Notas |
|---|---|---|
| id | bigserial PK | |
| name | varchar(40) | |
| type | varchar(10) | `GroupType` |
| image_url | varchar(300) | ruta relativa o null |
| invite_code | char(6) | único, 6 dígitos |
| created_by | bigint FK → users | |
| co_owner_id | bigint FK → users, **null** | copropietario (B09, 17/12/2026): un miembro que también puede editar el grupo; null = sin copropietario. Columna nueva con `null` para no romper las filas que ya hay en el servidor |
| created_at, updated_at | bigint | |
| deleted | boolean | por defecto false |

**group_members**

| Columna | Tipo | Notas |
|---|---|---|
| group_id | bigint FK → expense_groups | PK compuesta (group_id, user_id) |
| user_id | bigint FK → users | |
| joined_at, updated_at | bigint | |

**expenses**

| Columna | Tipo | Notas |
|---|---|---|
| id | bigserial PK | |
| group_id | bigint FK, null | null = gasto personal |
| created_by | bigint FK → users | |
| payer_id | bigint FK → users | en los personales = created_by |
| category_id | bigint FK → categories | |
| concept | varchar(60) | |
| description | varchar(300) | null |
| amount_cents | bigint | > 0 |
| expense_date | date | |
| payment_method | varchar(10) | `PaymentMethod` |
| receipt_url | varchar(300) | ruta relativa o null |
| split_type | varchar(8) | `SplitType`; null en los personales |
| created_at, updated_at | bigint | |
| deleted | boolean | |

Reglas: `group_id` es null ⇔ `split_type` es null. Si hay grupo, el pagador y los participantes son miembros, y las partes suman `amount_cents`.

**expense_splits** (solo en gastos compartidos)

| Columna | Tipo | Notas |
|---|---|---|
| expense_id | bigint FK → expenses | PK compuesta (expense_id, user_id) |
| user_id | bigint FK → users | |
| amount_cents | bigint | ≥ 0 |
| percent_bp | int | solo si `PERCENT`; si no, null |

Al editar un gasto se sustituyen todas sus partes. Viajan dentro del JSON del gasto.

**settlements**

| Columna | Tipo | Notas |
|---|---|---|
| id | bigserial PK | |
| group_id | bigint FK → expense_groups | |
| from_user_id | bigint FK → users | quien paga |
| to_user_id | bigint FK → users | quien recibe |
| amount_cents | bigint | > 0 |
| settlement_date | date | |
| note | varchar(100) | null |
| created_by | bigint FK → users | |
| created_at, updated_at | bigint | |
| deleted | boolean | |

No hay tabla de presupuestos: se descartaron (especificación, 6.12).

## 3. Objetos JSON

```jsonc
// User
{ "id": 7, "name": "Ana", "email": "ana@example.com", "avatarUrl": "images/3fa1c2.jpg", "updatedAt": 1765000000000 }

// Category
{ "id": 2, "name": "Restaurantes", "iconUrl": "images/categories/restaurants.png", "colorHex": "#E07A5F", "sortOrder": 2 }

// Group
{ "id": 3, "name": "Viaje a Sevilla", "type": "TRIP", "imageUrl": null, "inviteCode": "482913",
  "createdBy": 7, "coOwnerId": null, "createdAt": 1765000000000, "updatedAt": 1765000000000, "deleted": false }

// GroupMember
{ "groupId": 3, "userId": 9, "joinedAt": 1765000000000, "updatedAt": 1765000000000 }

// Expense compartido (en uno personal: groupId, splitType y splits son null)
{ "id": 41, "groupId": 3, "createdBy": 7, "payerId": 7, "categoryId": 2,
  "concept": "Cena", "description": null, "amountCents": 12000, "date": "2026-12-01",
  "paymentMethod": "CARD", "receiptUrl": "images/9be2d0.jpg", "splitType": "EQUAL",
  "splits": [
    { "userId": 7,  "amountCents": 3000, "percentBp": null },
    { "userId": 9,  "amountCents": 3000, "percentBp": null },
    { "userId": 11, "amountCents": 3000, "percentBp": null },
    { "userId": 12, "amountCents": 3000, "percentBp": null }
  ],
  "createdAt": 1765000000000, "updatedAt": 1765000000000, "deleted": false }

// Settlement
{ "id": 5, "groupId": 3, "fromUserId": 9, "toUserId": 7, "amountCents": 3000, "date": "2026-12-03",
  "note": null, "createdBy": 9, "createdAt": 1765000000000, "updatedAt": 1765000000000, "deleted": false }

// Error (cualquier respuesta 4xx o 5xx)
{ "error": "SPLIT_MISMATCH", "message": "Las partes no suman el importe del gasto" }
```

## 4. SQLite (caché local)

Mismas tablas y columnas que el servidor, con estas diferencias (todas **intencionadas**):
- `_id` (de `BaseColumns`) guarda el **id del servidor** (`INTEGER PRIMARY KEY`, sin autoincremento).
- No existen `pending_registrations` ni `password_hash` (son cosas del servidor: la contraseña nunca se guarda), y **no hay tabla de sesiones**: el token es un JWT autoválido que la app guarda cifrado en `SharedPreferences`.
- `group_members` y `expense_splits` no tienen `_id`; usan una clave única (`group_id`, `user_id`) y (`expense_id`, `user_id`).
- **No existe la columna `deleted`** en ninguna tabla local: lo que llega con `deleted: true` se **borra** de SQLite (y, si es un gasto, también sus partes). No hace falta conservar los borrados porque SQLite es solo una caché y el servidor los sigue devolviendo en cada sincronización desde `since` antiguo.
- **`users` local no tiene `created_at`** (la app no lo usa): solo `id`, `name`, `email`, `avatar_url` y `updated_at`.
- Booleanos como `INTEGER` 0/1; fechas como `TEXT` `yyyy-MM-dd`; marcas de tiempo como `INTEGER` (ms).
- Las imágenes no van en la BD: se guardan como archivos (ver [arquitectura, §9](arquitectura.md#9-imágenes)).
- `lastServerTime` (el `since` de la siguiente sincronización) va en `SharedPreferences` (`sync_prefs`).
- **Versión 2 (F29):** la tabla local de grupos gana `co_owner_id` (INTEGER, nullable). Al pasar de la versión 1 a la 2 se recrean las tablas **y se reinicia `lastServerTime`**, para que la siguiente sincronización sea completa y no se pierdan los datos antiguos.

## 5. Endpoints

Base: `BuildConfig.API_BASE_URL` (por defecto `https://api-clearaccounts.marcoszhou.dev/`; en local, `http://10.0.2.2:8080/` o `http://localhost:8080/`).

> Documentación interactiva: el backend la genera en `/swagger-ui.html` (y el JSON de OpenAPI en `/v3/api-docs`). Si no coincide con esta tabla, **manda este documento** y se corrige el código.

| Método | Ruta | Auth | Petición | Respuesta | Errores |
|---|---|---|---|---|---|
| GET | `/api/health` | No | — | `200 {"status":"ok"}` | — |
| POST | `/api/auth/register` | No | `{name, email, password}` | `202 {message}` (envía un código al correo; si ya había un registro pendiente lo sustituye) | 400 `VALIDATION_ERROR`, 409 `EMAIL_TAKEN` (este endpoint revela si un correo existe: aceptado), 415 `UNSUPPORTED_MEDIA_TYPE`, 429 `TOO_MANY_REQUESTS` |
| POST | `/api/auth/register/verify` | No | `{email, code, password}` (la **misma** contraseña del registro) | `201 {token, user}` (crea la cuenta y devuelve un JWT) | 400 `VALIDATION_ERROR`, 400 `WRONG_CODE`, 400 `CODE_EXPIRED`, 400 `REGISTRATION_MISMATCH`, 409 `EMAIL_TAKEN` |
| POST | `/api/auth/register/resend` | No | `{email}` | `202 {message}` (código nuevo, 5 min; máx. 3 reenvíos) | 400 `VALIDATION_ERROR`, 400 `CODE_EXPIRED`, 429 `TOO_MANY_REQUESTS` |
| POST | `/api/auth/login` | No | `{email, password}` | `200 {token, user}` | 400 `VALIDATION_ERROR`, 401 `BAD_CREDENTIALS`, 415 `UNSUPPORTED_MEDIA_TYPE` |
| POST | `/api/auth/logout` | Sí | — | `204` (sin efecto en el servidor: la app borra su token) | 401 |
| GET | `/api/me` | Sí | — | `200 User` | 401 (también si el usuario del token ya no existe) |
| PUT | `/api/me` | Sí | `{name, avatarUrl}` | `200 User` | 400 `VALIDATION_ERROR` (`name` 2–40; `avatarUrl` null o empieza por `"images/"`), 401 |
| GET | `/api/categories` | Sí | — | `200 [Category]` | 401 |
| POST | `/api/images` | Sí | multipart, campo `file` (JPEG o PNG, ≤ 5 MB) | `201 {"url": "images/…"}` | 400, 413 `PAYLOAD_TOO_LARGE` |
| GET | `/images/{archivo}` | No | — | la imagen | 404 |
| POST | `/api/expenses` | Sí | `ExpenseRequest` | `201 Expense` | 400 `VALIDATION_ERROR` o `SPLIT_MISMATCH`, 403 `NOT_MEMBER` |
| PUT | `/api/expenses/{id}` | Sí | `ExpenseRequest` | `200 Expense` | 400 `VALIDATION_ERROR` o `SPLIT_MISMATCH`, 403 `NOT_CREATOR`, 403 `NOT_MEMBER`, 404 `NOT_FOUND` |
| DELETE | `/api/expenses/{id}` | Sí | — | `204` | 403 `NOT_CREATOR`, 404 `NOT_FOUND` |
| POST | `/api/groups` | Sí | `{name, type, imageUrl}` | `201 Group` | 400 `VALIDATION_ERROR` |
| PUT | `/api/groups/{id}` | Sí | `{name, type, imageUrl}` (`imageUrl: null` quita la imagen) | `200 Group` | 400 `VALIDATION_ERROR`, 403 `NOT_CREATOR` (no es el creador **ni el copropietario**, desde B09), 404 `NOT_FOUND` |
| PUT | `/api/groups/{id}/co-owner` | Sí | `{userId}` (id de un miembro, o `null` para quitarlo) | `200 Group` (con `coOwnerId`) | 400 `VALIDATION_ERROR` (`userId` no es miembro o es el creador), 403 `NOT_CREATOR` (solo el creador; tampoco el copropietario), 404 `NOT_FOUND` (B09) |
| POST | `/api/groups/join` | Sí | `{code}` | `200 Group` (también si ya era miembro) | 400 `VALIDATION_ERROR`, 404 `INVALID_CODE` |
| POST | `/api/groups/{id}/settlements` | Sí | `{fromUserId, toUserId, amountCents, date, note}` | `201 Settlement` | 400 `VALIDATION_ERROR`, 403 `NOT_MEMBER`, 404 `NOT_FOUND` (grupo inexistente o borrado) |
| DELETE | `/api/settlements/{id}` | Sí | — | `204` | 403 `NOT_CREATOR`, 404 `NOT_FOUND` (también si ya estaba borrada) |
| GET | `/api/sync?since={ms}` | Sí | — | `200 SyncResponse` | 401 |
| GET | `/join/{code}` | No | — | página puente (F19, **PENDIENTE**) | — |

Todo endpoint con Auth «Sí» responde 401 `UNAUTHORIZED` si falta el token, no es válido o ha caducado.

**No hay `GET` de listas de gastos ni de grupos**: la app obtiene todo lo que muestra con `GET /api/sync` (el servidor es la fuente de verdad y SQLite la caché). Por eso **F22–F26** (saldos por persona, historial entre dos, historial de pagos e Inicio) **no cambian este contrato ni el esquema de SQLite**: se calculan en la app con lo que ya trae `/api/sync`, y borrar un pago usa el `DELETE /api/settlements/{id}` que ya existe.

Las imágenes de `/images/…` no piden token para que el `ImageLoader` sea sencillo: tienen nombres aleatorios (UUID) y solo las ve quien conoce la ruta. Es aceptable para el proyecto.

**ExpenseRequest**

```json
{ "groupId": 3, "payerId": 7, "categoryId": 2, "concept": "Cena", "description": null,
  "amountCents": 12000, "date": "2026-12-01", "paymentMethod": "CARD", "receiptUrl": null,
  "splitType": "EQUAL",
  "splits": [ { "userId": 7, "amountCents": 3000, "percentBp": null } ] }
```

En un gasto personal, `groupId`, `splitType` y `splits` van a `null` y el servidor pone `payerId` = el usuario del token. Al editar no se puede cambiar `groupId`.

### 5.1 Sincronización

`GET /api/sync?since=0` devuelve todo; las siguientes veces se envía el `serverTime` de la respuesta anterior.

```json
{ "serverTime": 1765000123456,
  "users": [], "categories": [], "groups": [], "members": [], "expenses": [], "settlements": [] }
```

- **`users` se devuelven SIEMPRE completos**, sin filtrar por `since`: el usuario del token y todos los miembros de sus grupos (la app los necesita para mostrar nombres).
- **`categories`**: todas, sin filtrar por `since`.
- **`groups`, `members`, `expenses` y `settlements`**: los visibles para mí con `updatedAt >= since`, **incluidos los borrados** (`deleted: true`):
  - `groups`, `members` y `settlements`: los de mis grupos.
  - `expenses`: mis gastos personales y los de mis grupos.
- Se usa `>=` (no `>`): algo puede llegar repetido, pero no importa porque la app lo guarda con «insertar o reemplazar».
- Cuando me uno a un grupo después de `since` (`joinedAt >= since`), esa sincronización trae **todo** el contenido de ese grupo aunque sea antiguo (grupo, miembros, gastos y liquidaciones; el servidor trata ese grupo como si `since` fuera 0).
- La app guarda todo en una transacción y, después, guarda `serverTime`.

## 6. Errores

| HTTP | `error` | Cuándo |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Un campo no es válido (el `message` dice cuál) |
| 400 | `SPLIT_MISMATCH` | Las partes no suman el importe o hay participantes que no son miembros |
| 401 | `UNAUTHORIZED` | Falta el token, no es un JWT válido, ha caducado o está manipulado → la app cierra la sesión |
| 400 | `WRONG_CODE` | Código de verificación incorrecto (el `message` dice cuántos intentos quedan) |
| 400 | `CODE_EXPIRED` | No hay registro pendiente, el código ha caducado (5 min), se agotaron los 5 intentos o se pidieron más de 3 reenvíos (el registro queda agotado, no borrado) |
| 400 | `REGISTRATION_MISMATCH` | En `/register/verify` el código es correcto pero la contraseña no es la del registro pendiente; se borra la pendiente y hay que volver a registrarse |
| 401 | `BAD_CREDENTIALS` | Correo o contraseña incorrectos |
| 403 | `NOT_MEMBER` | No eres miembro del grupo |
| 403 | `NOT_CREATOR` | Solo el creador puede hacerlo |
| 403 | `FORBIDDEN` | Autenticado pero sin permiso (regla general de seguridad) |
| 404 | `NOT_FOUND` | No existe |
| 404 | `INVALID_CODE` | Código de invitación incorrecto |
| 405 | `METHOD_NOT_ALLOWED` | El método HTTP no está permitido en esa ruta |
| 409 | `EMAIL_TAKEN` | El correo ya está registrado |
| 409 | `CONFLICT` | Conflicto genérico con los datos guardados (p. ej. una restricción de la base de datos); cada servicio traduce sus casos concretos a un código propio, como `EMAIL_TAKEN` |
| 413 | `PAYLOAD_TOO_LARGE` | Imagen de más de 5 MB |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | El cuerpo no es JSON (falta `Content-Type: application/json`) |
| 429 | `TOO_MANY_REQUESTS` | Se pidió otro código al mismo correo antes de 60 s (`message`: «Espera N segundos antes de pedir otro código») |
| 500 | `INTERNAL_ERROR` | Error del servidor |

## 7. Datos iniciales

Categorías (id · nombre · color): 1 Alimentación `#2A9D8F` · 2 Restaurantes `#E07A5F` · 3 Transporte `#3D5A80` · 4 Ocio `#9B5DE5` · 5 Compras `#F4A261` · 6 Hogar `#8D6E63` · 7 Salud `#E63946` · 8 Suscripciones `#457B9D` · 9 Viajes `#00B4D8` · 10 Otros `#9E9E9E`.
Iconos PNG servidos por el backend en `images/categories/`.

## 8. Pruebas rápidas del backend

Flujo de registro completo (en PowerShell, ver [`backend-guia.md`](backend-guia.md) para las comillas):

```bash
# 1) Registro: responde 202 y envía un código de 6 dígitos al correo
curl -X POST http://localhost:8080/api/auth/register -H "Content-Type: application/json" \
     -d '{"name":"Ana","email":"ana@example.com","password":"12345678"}'
# El código se lee en Mailpit: http://localhost:8025

# 2) Verificación: responde 201 con el JWT; la cuenta se crea aquí.
#    Lleva la MISMA contraseña del paso 1 (si no, 400 REGISTRATION_MISMATCH)
curl -X POST http://localhost:8080/api/auth/register/verify -H "Content-Type: application/json" \
     -d '{"email":"ana@example.com","code":"123456","password":"12345678"}'

# 2b) Si el código no llega o caduca, se pide otro (60 s después del anterior; si no,
#     429 TOO_MANY_REQUESTS; como máximo 3 veces)
curl -X POST http://localhost:8080/api/auth/register/resend -H "Content-Type: application/json" \
     -d '{"email":"ana@example.com"}'

# 3) Con el JWT: datos del usuario y cierre de sesión
curl http://localhost:8080/api/me -H "Authorization: Bearer <token>"
curl -X POST http://localhost:8080/api/auth/logout -H "Authorization: Bearer <token>"

curl "http://localhost:8080/api/sync?since=0" -H "Authorization: Bearer <token>"
```

## 9. Historial de cambios

| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-05 | Primera versión (propuesta de contrato) | Marcos (con IA) |
| 2026-12-05 | Se quita la tabla `budgets` (presupuestos descartados) | Marcos (con IA) |
| 2026-12-05 | B02: registro con código por correo (`pending_registrations`, `/register` 202, `/register/verify` 201, `/register/resend` 202) y errores `WRONG_CODE` y `CODE_EXPIRED` | Marcos (con IA) |
| 2026-12-05 | Autenticación con **Spring Security + JWT HS256** (caducidad 30 días): fuera la tabla `sessions`, el logout ya no invalida el token en el servidor y 401 también si el JWT caduca o se manipula | Marcos (con IA) |
| 2026-12-06 | §5: la documentación interactiva está en `/swagger-ui.html` (JSON en `/v3/api-docs`); si no coincide con este documento, manda el documento | Marcos (con IA) |
| 2026-12-06 | B02.5: `/register/verify` pide también `password` (400 `REGISTRATION_MISMATCH` si no es la del registro); 60 s entre correos (429 `TOO_MANY_REQUESTS`) y máx. 3 reenvíos, que no reinician los intentos; columnas `last_sent_at` y `resend_count`; error 415 `UNSUPPORTED_MEDIA_TYPE` | Marcos (con IA) |
| 2026-12-06 | B02.6: `pending_registrations` sin `created_at` y con `last_sent_at`/`resend_count` no nulos; el registro pendiente ya no se borra al agotarse (queda «agotado» con `CODE_EXPIRED` y un `register` inmediato da 429); errores `VALIDATION_ERROR` en login/verify/resend, 405 `METHOD_NOT_ALLOWED` y 409 `CONFLICT` | Marcos (con IA) |
| 2026-12-17 | Contrato al día con B01–B07: §4 SQLite sin `deleted` ni `users.created_at`; §5 errores reales de `PUT /api/me` (400 `VALIDATION_ERROR`), `GET /api/categories` (401), `PUT /api/expenses/{id}` (400/403/404), `PUT /api/groups/{id}` (400/404), `POST /api/groups/join` (400), liquidaciones (400/403/404) y borrar liquidación (404 también si ya estaba borrada); nota de que no hay `GET` de listas (se usa `/api/sync`); §5.1 `users` y `categories` se devuelven siempre completos | Marcos (con IA) |
| 2026-12-17 | §5: nota de que F22–F26 no cambian el contrato ni SQLite (todo sale de `/api/sync`) | Marcos (con IA) |
| 2026-12-17 | B09/F29: `expense_groups.co_owner_id` (nullable), `coOwnerId` en el JSON de `Group`, `PUT /api/groups/{id}/co-owner`, `PUT /api/groups/{id}` también para el copropietario e `imageUrl: null` para quitar la imagen; §4 SQLite versión 2 con reinicio de `lastServerTime` | Marcos (con IA) |
