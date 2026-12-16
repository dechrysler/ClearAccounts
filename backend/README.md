# Backend de ClearAccounts

Servidor del proyecto: **Spring Boot + PostgreSQL**, en Java. La app Android habla con él
por HTTP (JSON). Ahora mismo incluye el estado del servidor, el registro con código por
correo, el login, la sesión con **JWT**, `GET /api/me` y el logout.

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
- [`docs/modelo-datos-y-api.md`](../docs/modelo-datos-y-api.md): el contrato (tablas, JSON,
  endpoints y errores).
- Swagger UI, con el backend arrancado: <http://localhost:8080/swagger-ui.html>.
- Correo de pruebas (Mailpit): <http://localhost:8025>.
