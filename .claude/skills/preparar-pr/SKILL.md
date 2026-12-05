---
name: preparar-pr
description: Comprobaciones antes de abrir un Pull Request de una rama personal (dev/<nombre>) a main en ClearAccounts. Úsala cuando el humano diga que ha terminado una funcionalidad o quiera abrir o preparar un PR. Revisa la rama, la compilación, los tests, el alcance del diff, los secretos, las reglas del proyecto y la documentación, y redacta la descripción del PR. Nunca hace commit, push ni merge sin consentimiento.
---

# Preparar un Pull Request

Objetivo: que lo que entra en `main` compile, cumpla las reglas de `AGENTS.md` y que el humano sepa explicarlo. Recuerda: cualquier comando de git que cambie algo necesita el «sí» del humano en ese momento.

## 1. Rama y estado (solo lectura)

```bash
git status
git rev-parse --abbrev-ref HEAD
```

- Tiene que ser `dev/<nombre>` de quien te habla, nunca `main`.
- Si hay cambios sin commitear, pregunta si hay que incluirlos en el PR y propón el commit.

## 2. Traer lo último de main (con permiso)

Propón ejecutar `git fetch origin` y `git merge origin/main`. Si hay conflictos, enséñaselos al humano y resolvedlos juntos: no decidas tú qué versión se queda en código ajeno.

## 3. Compilar y pasar los tests

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest
```

Si se ha tocado `backend/`: `cd backend; .\mvnw.cmd -B verify`. Si algo falla, arréglalo (dentro de la funcionalidad) o explica por qué falla. Da el resultado real.

## 4. Revisar el diff

```bash
git diff --stat origin/main...HEAD
git diff origin/main...HEAD
```

Comprueba y apunta cada punto:

- [ ] Solo hay archivos de la funcionalidad (y cambios mínimos en los archivos compartidos de `AGENTS.md` §5).
- [ ] Ningún secreto: `local.properties`, `.env`, keystores, contraseñas, tokens, IP o credenciales del servidor.
- [ ] Ningún archivo `.kt` ni código Compose.
- [ ] Dependencias: si cambian `gradle/libs.versions.toml` o `app/build.gradle.kts`, que solo sean las aprobadas (`docs/arquitectura.md` §2).
- [ ] Ningún texto de interfaz escrito a mano en layouts o en Java (busca `android:text="` sin `@string/`).
- [ ] Ningún SQL fuera de `data/local/dao` (busca `rawQuery`, `execSQL` y `.query(` en `ui/`).
- [ ] Ninguna llamada de red ni de base de datos en el hilo principal (`.execute()` de Retrofit o DAOs llamados desde Activities o Fragments sin executor).
- [ ] Javadoc y comentarios en español en las clases y métodos nuevos.
- [ ] Tests JUnit para la lógica nueva de `domain/`.
- [ ] Documentación actualizada si cambia algo de `docs/`, con su línea en el «Historial de cambios».

## 5. Commit y push (con permiso)

- Si falta, propón el commit con un mensaje que empiece por el ID: `F04: lista de gastos con imágenes`.
- Propón `git push origin dev/<nombre>`. El hook `pre-push` impide subir a otra rama.

## 6. Descripción del Pull Request

El humano abre el PR en GitHub (*base*: `main` ← *compare*: `dev/<nombre>`) y lo fusiona él cuando el CI esté en verde. Dale este texto rellenado (es la plantilla de `.github/pull_request_template.md`):

```markdown
## Funcionalidad
F04 — Lista de gastos con imágenes y filtros

## Qué cambia
- …

## Cómo probarlo
1. …

## Requisito de la rúbrica que cubre
…

## Comprobaciones
- [x] Compila (`assembleDebug`) y pasan los tests (`testDebugUnitTest`)
- [x] Solo toca lo de esta funcionalidad (y lo mínimo de los archivos compartidos)
- [x] Sin secretos ni `local.properties`
- [x] Sin dependencias nuevas que no estén aprobadas
- [x] Textos en `strings.xml` y comentarios en español
- [x] Documentación actualizada si cambia algo de `docs/`
- [ ] Sé explicar todo el código de este Pull Request ← lo marca el humano
```

## 7. Después de fusionar

Recuérdale al humano que avise en el grupo, para que todos traigan `main` a su rama (`git fetch origin` + `git merge origin/main`).
