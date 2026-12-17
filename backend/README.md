# Backend de ClearAccounts

Servidor del proyecto: **Spring Boot + PostgreSQL**, en Java. La app Android habla con él
por HTTP (JSON). Estado (17/12/2026): **B01–B07 hechos y probados**, con **115 tests en
verde**: health, registro con código por correo, login, sesión con **JWT**, `GET/PUT /api/me`,
logout, categorías e imágenes, gastos, grupos y unirse con código, liquidaciones y
`GET /api/sync`. Desde el 17/12 está **desplegado** en `https://api-clearaccounts.marcoszhou.dev`
(B08, `docker-compose.prod.yml`) y la app apunta ahí por defecto. Para desarrollar se arranca
en **local** con Docker en el PC de cada uno, y la app se conecta a él con
`clearaccounts.backend=local` en `local.properties` (`http://10.0.2.2:8080/` en el emulador o
`http://localhost:8080/` con `adb reverse` en un móvil real). El contrato completo
está en [`docs/modelo-datos-y-api.md`](../docs/modelo-datos-y-api.md).

## Arrancarlo en local (Windows / PowerShell)

Todo desde la carpeta `backend/`.

**Solo con Docker** (equipo de Android; hace falta Docker Desktop abierto, no Java):

```powershell
Copy-Item .env.example .env       # solo la primera vez: rellena DB_PASSWORD y JWT_SECRET
docker compose up -d --build      # PostgreSQL, Mailpit y el backend en http://localhost:8080
docker compose logs -f backend    # ver el log del backend
docker compose up -d --build backend   # reconstruir tras un git pull
docker compose down               # parar todo
```

**Para desarrollar el backend** (hace falta Java 25 y Docker Desktop abierto):

```powershell
docker compose up -d postgres mailpit   # solo PostgreSQL y Mailpit
.\mvnw.cmd spring-boot:run              # el backend, en http://localhost:8080
.\mvnw.cmd test                         # tests (no necesitan Docker ni .env)
```

Si el contenedor `backend` está arriba ocupa el 8080: `docker compose stop backend`.

`.env` no se sube a git (el repositorio es público). Cómo generar `JWT_SECRET`, cómo
arrancarlo en otro ordenador y los problemas típicos están en
[`docs/backend-guia.md`](../docs/backend-guia.md).

## Más información

- [`docs/backend-guia.md`](../docs/backend-guia.md): conceptos, flujos, orden para leer el
  código y cómo probarlo.
- [`docs/backend-guia.md` §9 «Despliegue en el servidor (B08)»](../docs/backend-guia.md#9-despliegue-en-el-servidor-b08): `docker-compose.prod.yml`, Nginx/`proxy` y correo por Gmail.
- [`docs/modelo-datos-y-api.md`](../docs/modelo-datos-y-api.md): el contrato (tablas, JSON,
  endpoints y errores).
- Swagger UI (todos los controladores; el botón **Authorize** vale para el resto de
  endpoints): <http://localhost:8080/swagger-ui.html>.
- Correo de pruebas (Mailpit): <http://localhost:8025>.
- Estado del proyecto, cómo arrancarlo y qué falta: [`docs/estado-del-proyecto.md`](../docs/estado-del-proyecto.md).
