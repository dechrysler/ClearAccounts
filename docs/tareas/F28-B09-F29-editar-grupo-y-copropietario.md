# Encargo F28, B09 y F29: editar grupo con sus textos, foto opcional y copropietario

> **Para el agente que programe (y para quien lo revise).** Fecha: **17/12/2026**. Lo ha
> pedido Marcos y lo ha documentado Opus; lo programa **Sonnet**, **una tarea cada vez y en
> este orden: F28 → B09 → F29**. Reglas en [`AGENTS.md`](../../AGENTS.md); qué hace la app en
> [especificación §4.9, §4.10.1 y §6.7](../especificacion-funcional.md); contrato en
> [`modelo-datos-y-api.md`](../modelo-datos-y-api.md) (§2, §3, §4, §5 y §6).

## 0. Contexto y decisiones

**Lo que pasa hoy:**

- Al pulsar **Editar grupo** se abre `GroupFormActivity` con el título «Editar grupo», pero
  el botón sigue diciendo **«Crear grupo»** y el resto se ve igual que al crear.
- La **foto del grupo ya es opcional** al crear y al editar (cámara o galería; se sube con
  `POST /api/images` y su ruta va en `imageUrl`), pero **no se puede quitar** una vez puesta.
- Solo el **creador** puede editar el grupo (`GroupService.update` → 403 `NOT_CREATOR`).

**Decisiones (Marcos, 17/12/2026):**

1. El formulario en modo edición tiene sus propios textos y permite **quitar la foto**.
2. Los grupos pueden tener foto **opcional** (ya es así); se puede poner, cambiar o quitar al
   crear y al editar, y se ve en la lista, en el detalle y en la información del grupo.
3. El creador puede nombrar a **un copropietario** (como mucho uno por grupo) entre los
   miembros, cambiarlo o quitarlo. El copropietario puede **editar el grupo** (nombre, tipo e
   imagen) igual que el creador; **no** puede nombrar ni quitar copropietarios. Todo lo demás
   (gastos, pagos, invitar) sigue igual para todos los miembros.

**Regla de oro (servidor con datos, [`backend-guia.md` §9.1](../backend-guia.md#91-cambiar-el-backend-sin-romper-el-servidor)):**
la columna nueva admite `null` (tipo objeto `Long`, sin `nullable = false`); no se renombra
ni se borra nada. Los grupos que ya existen quedan con `co_owner_id = null`.

**Compatibilidad:** la app antigua (release v1.0) ignora el campo nuevo `coOwnerId` (Gson
ignora lo que no conoce), así que sigue funcionando con el servidor nuevo. La app nueva
necesita el servidor nuevo para nombrar copropietario: **el backend (B09) se despliega antes
de publicar la app con F29**. Lo despliega Marcos tras fusionar en `main`.

## 1. F28 — Editar grupo con sus textos y quitar la foto (solo app)

**Dónde:** `GroupFormActivity`, `res/layout/activity_group_form.xml`, `strings.xml` (bajo
`<!-- F28 -->`).

**Qué:**

1. En modo edición (`EXTRA_GROUP_ID > 0`): título `group_edit_title` («Editar grupo», ya
   existe), botón **`group_save_changes`** («Guardar cambios») en vez de «Crear grupo» y
   `Toast` `group_saved` como ahora. Revisa **todos** los textos visibles del formulario (y la
   descripción accesible de la foto) para que ninguno hable de «crear» en edición. En modo
   creación, todo queda como está.
2. Diálogo de la foto (`showImageSourceDialog`): además de galería y cámara, **«Quitar foto»**
   (`group_photo_remove`) si hay foto elegida o guardada. Al quitarla: se vacían
   `selectedGroupImageUri` y `currentImageUrl`, vuelve el «+» y al guardar se envía
   `imageUrl = null` (el backend ya lo acepta y deja el grupo sin imagen).
3. Comprueba que la imagen del grupo (o `ic_group` si no tiene) se ve en la lista de Grupos
   (`GroupAdapter`), la cabecera del detalle (`GroupDetailActivity`) y la información del
   grupo (`GroupInfoActivity`), y que tras editarla se refresca al volver (`onResume`). Si
   algo no se refresca, arréglalo con el mínimo cambio.

**Verificación:** crear un grupo sin foto y otro con foto; editar uno: título «Editar grupo»,
botón «Guardar cambios», cambiar la foto, quitarla y guardar → en la lista, el detalle y la
información se ve el cambio.

## 2. B09 — Backend: copropietario del grupo

**Dónde (en `backend/`):** `group/ExpenseGroup`, `group/GroupDto`, `group/GroupService`,
`group/GroupController`, DTO nuevo `group/CoOwnerRequest`, tests en `GroupServiceTest` y
`GroupControllerTest`. Lee antes la skill `backend-spring` y `docs/backend-guia.md` §9.1.

**Qué:**

1. **Entidad:** `ExpenseGroup` gana `@Column(name = "co_owner_id") private Long coOwnerId;`
   (nullable, sin valor por defecto: `null` = sin copropietario), con getter y un método
   `setCoOwner(Long userId)` que también actualiza `updatedAt` (para que la sincronización
   lo lleve a los demás móviles).
2. **JSON:** `GroupDto` gana `Long coOwnerId` (después de `createdBy`). Sale en todas las
   respuestas de grupo y en `/api/sync`.
3. **Endpoint nuevo:** `PUT /api/groups/{id}/co-owner` con cuerpo `{"userId": 9}` para
   nombrar o cambiar, o `{"userId": null}` para quitarlo. Responde `200 Group`.
   - 404 `NOT_FOUND`: el grupo no existe o está borrado.
   - 403 `NOT_CREATOR`: quien llama no es el creador («Solo el creador puede nombrar al
     copropietario»).
   - 400 `VALIDATION_ERROR`: `userId` no es miembro del grupo, o es el propio creador.
4. **Editar grupo:** `GroupService.update` deja editar al creador **o al copropietario**; el
   mensaje del 403 `NOT_CREATOR` pasa a «Solo el creador o el copropietario pueden editar
   este grupo». El copropietario **no** puede llamar a `/co-owner` (403 `NOT_CREATOR`).
5. **Tests** (los 115 que hay siguen en verde): nombrar copropietario (200 y `coOwnerId` en
   la respuesta), quitarlo con `null`, 403 si no es el creador (también si lo intenta el
   copropietario), 400 si no es miembro o es el creador, 404 si el grupo no existe, el
   copropietario puede editar el grupo y otro miembro sigue recibiendo 403, y `/api/sync`
   devuelve `coOwnerId`.
6. Swagger: `@Operation(summary = ...)` en el endpoint nuevo, como los demás.

**Verificación:** `cd backend; .\mvnw.cmd test` en verde; probar en local con Docker
(`docker compose up -d --build backend`) y Swagger.

**Despliegue (lo hace Marcos tras fusionar en `main`):** `git pull` y
`docker compose -f docker-compose.prod.yml up -d --build` en el servidor; después, revisar
que el log no tiene avisos del `ALTER TABLE` (`... logs backend | grep -i warn`) y que
`/api/sync` devuelve `coOwnerId`.

## 3. F29 — App: copropietario del grupo

**Dónde:** `data/model/Group` (+ test de JSON en `ModelJsonTest`), `ClearAccountsContract`
(`GroupEntry.COLUMN_CO_OWNER_ID`), `ClearAccountsDbHelper` (versión 2), `SQLiteGroupDao`,
`data/remote/ApiService` + DTO `data/remote/dto/CoOwnerRequest`, `GroupRepository`,
`GroupDetail`, `GroupInfoActivity`, `res/layout/item_group_member.xml`,
`data/repository/SyncRepository`, `strings.xml` (bajo `<!-- F29 -->`). Son archivos
compartidos: cambios mínimos.

**Qué:**

1. **Modelo y SQLite:** `Group` gana `@Nullable Long coOwnerId`; la tabla `groups` local gana
   la columna `co_owner_id INTEGER` (nullable) y el DAO la guarda y la lee.
2. **Migración de SQLite (arregla un fallo que ya existía):** sube `DATABASE_VERSION` a **2**.
   `onUpgrade` ya borra y recrea las tablas, pero **no reiniciaba el `since`** de
   `SyncRepository` (`sync_prefs`, clave `last_server_time`), así que tras la migración solo
   se descargaría lo cambiado desde la última vez y los datos antiguos desaparecerían del
   móvil. Arréglalo: al hacer `onUpgrade`, borra esa clave (por ejemplo, guardando el
   `Context` de aplicación en el helper o exponiendo en `SyncRepository` un método estático
   `resetSince(Context)` que use el helper). Así la siguiente sincronización es completa
   (`since = 0`), como dice [arquitectura §8](../arquitectura.md#8-base-de-datos-local-sqlite).
   Verifica que tras instalar la versión nueva encima de la antigua se ven todos los grupos,
   gastos y pagos.
3. **API:** `@PUT("api/groups/{id}/co-owner") Call<Group> setCoOwner(@Path("id") long id,
   @Body CoOwnerRequest body)`; `CoOwnerRequest` con `@Nullable Long userId` (Gson debe
   enviar `"userId": null` al quitarlo: comprueba que el `RetrofitClient` no omite los
   nulos o usa un `JsonObject`; añade un test en `ApiDtoJsonTest`).
4. **Repositorio:** `GroupRepository.setCoOwner(long groupId, @Nullable Long userId,
   RepositoryCallback<Group>)`: con conexión, guarda el grupo devuelto en SQLite y entrega
   el resultado en el hilo principal; errores con `ApiErrors` (403/400/404) y sin red
   `needs_connection`. `GroupDetail` gana `isCoOwnerMe()` y **`canEdit()`** (= creador o
   copropietario) y el id del copropietario.
5. **Información del grupo (`GroupInfoActivity`):**
   - En la lista de miembros, marca `group_info_co_owner` («Copropietario») en el
     copropietario (igual que «Creador»).
   - **Editar grupo** visible si `canEdit()` (creador o copropietario).
   - Solo si **soy el creador**: pulsar la fila de otro miembro abre un diálogo con
     «Nombrar copropietario» (`group_co_owner_set`) o, si ya lo es, «Quitar como
     copropietario» (`group_co_owner_remove`); con conexión y `Toast` de resultado
     (`group_co_owner_saved`, `group_co_owner_removed`). Si ya hay otro copropietario,
     nombrar a uno nuevo lo sustituye (avísalo en el texto del diálogo:
     `group_co_owner_replace`, «Sustituirá a %1$s»). Pulsar mi propia fila no hace nada.
6. Las demás pantallas que miraban `isCreatedByMe()` para **editar el grupo** pasan a usar
   `canEdit()`. Nada más cambia de permisos.

**Verificación:** compilar y tests (`ModelJsonTest` y `ApiDtoJsonTest` con `coOwnerId`); con
el backend B09 en local (`clearaccounts.backend=local`): el creador nombra copropietario a
otro miembro → aparece «Copropietario»; en el móvil del copropietario, tras sincronizar,
puede editar el grupo; el creador lo quita → deja de poder; un miembro normal no ve las
opciones. Instalar encima de la versión anterior y comprobar que no se pierden datos.

## 4. Historial de cambios

| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-17 | Primera versión: F28 (textos de editar grupo y quitar foto), B09 (copropietario en el backend) y F29 (copropietario en la app y arreglo del `since` al migrar SQLite) | Marcos (con IA, Opus) |
