---
name: patrones-android
description: Plantillas y reglas de los patrones Android del curso aplicados a ClearAccounts (Java + XML). Úsala antes de escribir código Android de red (Retrofit + Gson), hilos y repositorios, SQLite (Contract, DbHelper, DAO), listas (ListView + BaseAdapter + ViewHolder), imágenes, JobService, notificaciones, fragments y navegación, compartir (texto, imagen, FileProvider), permisos, cámara, galería, QR o sesión (Android Keystore).
---

# Patrones Android de ClearAccounts

Estas plantillas siguen lo que enseña el profesor en las sesiones de Moodle, adaptado a ClearAccounts. Seguirlas hace que el código de los tres sea coherente y más fácil de defender.

## Cómo usar esta skill

1. Lee **solo** la referencia del tema que vas a implementar (tabla de abajo).
2. Adapta la plantilla a la funcionalidad: nombres reales, textos en `strings.xml` y comentarios en español.
3. Si la plantilla no encaja con lo que pide la funcionalidad, **pregunta** antes de inventar otro patrón.
4. Las plantillas son orientativas: si en el código ya existe la clase (porque la hizo otra funcionalidad), úsala en vez de crear otra.

| Tema | Referencia | Sesión del curso |
|---|---|---|
| Red con Retrofit + Gson | [references/red-retrofit.md](references/red-retrofit.md) | 7b y GSON |
| Hilos, repositorios y callbacks | [references/hilos-repositorios.md](references/hilos-repositorios.md) | 6 y 8b |
| SQLite: Contract, DbHelper y DAO | [references/sqlite.md](references/sqlite.md) | 8b |
| ListView + BaseAdapter + ViewHolder | [references/listview-adapter.md](references/listview-adapter.md) | 7 |
| Imágenes: descarga, caché y subida | [references/imagenes.md](references/imagenes.md) | 1, 7 y 8a |
| JobService + JobScheduler | [references/jobservice.md](references/jobservice.md) | 9 |
| Notificaciones | [references/notificaciones.md](references/notificaciones.md) | Notificaciones paso a paso |
| Fragments y barra inferior | [references/fragments-navegacion.md](references/fragments-navegacion.md) | Fragments paso a paso |
| Compartir texto e imágenes | [references/compartir.md](references/compartir.md) | 4 e Intent compartir |
| Permisos, cámara, galería y QR | [references/permisos-camara-qr.md](references/permisos-camara-qr.md) | 10 y getActivityResult |
| Sesión y token cifrado | [references/sesion-keystore.md](references/sesion-keystore.md) | 8a |

## Reglas que valen para todo

- Solo Java (compatibilidad 11) y XML. Nada de Kotlin, Compose, Room, RecyclerView en las listas de la rúbrica, WorkManager ni AsyncTask.
- Nada de red ni de base de datos en el hilo principal; nada de SQL fuera de los DAOs.
- Dinero en céntimos (`long`), mostrado con `Money` (formato español).
- Los ids `R.id.…` no son constantes en este proyecto: usa `if / else if`, no `switch`.
- Strings con `equals()` y la constante delante: `Intent.ACTION_SEND.equals(action)`.
- Al volver de un hilo a la UI: `if (isFinishing() || isDestroyed()) return;` en Activities y `if (!isAdded()) return;` en Fragments.
- Errores para el usuario con `Toast` y textos de `strings.xml`; para depurar, `Log.e(TAG, …)` con `private static final String TAG = "NombreDeLaClase";`.
- Cada clase y método público con Javadoc en español que explique qué hace y por qué.
