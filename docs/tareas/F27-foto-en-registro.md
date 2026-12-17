# Encargo F27: foto de perfil opcional al crear la cuenta

> **Para el agente que programe (y para quien lo revise).** Fecha: **17/12/2026**. Decidido
> por el equipo y documentado por Opus. Reglas generales en [`AGENTS.md`](../../AGENTS.md);
> qué debe hacer la pantalla en [especificación §4.2](../especificacion-funcional.md#42-registeractivity--f02).

## 0. Contexto y decisión

- La especificación (§4.2) ya pedía una **foto de perfil opcional** en el registro, pero
  nunca se programó: `activity_register.xml` tiene el círculo «+» (`@id/tvRegisterPhoto`,
  de la pantalla de chrysler) y `RegisterActivity` no hace nada con él.
- **Decisión (17/12/2026):** al crear la cuenta se puede elegir una foto (cámara o
  galería) y **se sube si la ha elegido**. No es obligatoria.
- **Sin cambios en el backend ni en la API.** `POST /api/images` pide token y en el
  registro todavía no hay cuenta, así que la foto se sube **después** de verificar el
  código (que ya devuelve el JWT) y se guarda con `PUT /api/me` (`{name, avatarUrl}`), igual
  que hace Perfil (`ProfileFragment.uploadAvatar`).

## 1. Qué hay que hacer

**Dónde:** `RegisterActivity`, `res/layout/activity_register.xml`, `strings.xml` (bajo
`<!-- F27 -->`). Se reutilizan `util/PhotoPicker`, `ImageRepository.upload` y
`UserRepository.updateMe`; no se crean repositorios nuevos.

1. **Elegir la foto.** El círculo de la foto pasa a ser un `FrameLayout` con un
   `ShapeableImageView` redondo (`@style/ShapeAppearance.ClearAccounts.Circle`) para la
   vista previa y el «+» encima mientras no haya foto (mismo tamaño y fondo que ahora). Al
   pulsarlo, un diálogo «Hacer foto / Elegir de la galería» (y «Quitar foto» si ya hay
   una), como en `ProfileFragment` y `GroupFormActivity`. La cámara pide el permiso
   `CAMERA` en tiempo de ejecución antes de abrirse (ver [arquitectura §12](../arquitectura.md#12-sesión-configuración-y-seguridad),
   «Cámara y ZXing»); la galería usa el Photo Picker, que no pide permisos.
2. **Vista previa.** Al elegirla se muestra en el círculo (la URI local, sin subirla
   todavía). Se conserva al girar la pantalla: `photoPicker.saveState/restoreState` y la
   URI elegida en `onSaveInstanceState`.
3. **Subirla al terminar el registro.** En `showVerifyCodeDialog`, cuando
   `verifyRegistration` va bien y ya se ha llamado a `SessionManager.startSession(...)`:
   - **sin foto**: abrir `MainActivity` como ahora;
   - **con foto**: `Toast` `register_photo_uploading` («Subiendo la foto de perfil…»),
     `ImageRepository.upload(uri)` → `UserRepository.updateMe(nombre del formulario,
     rutaDevuelta)` → abrir `MainActivity`. Si algo falla (sin conexión, 413, error del
     servidor), **la cuenta ya está creada**: `Toast` `register_photo_failed` («No se pudo
     subir la foto. Puedes ponerla desde Perfil») y se abre `MainActivity` igual.
   - Mientras sube, el botón «Verificar» sigue desactivado para no repetir la petición; el
     diálogo se cierra al abrir `MainActivity`.
4. Comprobar `isFinishing() || isDestroyed()` en cada callback, como el resto de la clase.

**Límites:** no cambies la validación del formulario, el flujo del código (verificar,
reenviar, `REGISTRATION_MISMATCH`) ni `AuthRepository`. Sin dependencias nuevas. No toques
`backend/`. La contraseña sigue solo en memoria.

**Verificación:** compila y tests en verde; registrar una cuenta **sin foto** funciona como
antes; registrar otra **con foto de la galería** y otra **con la cámara**: al entrar, Perfil
muestra la foto y los demás miembros de un grupo la ven (la foto sale en la información del
grupo de F22); girar la pantalla tras elegir la foto la conserva; con la subida fallando
(por ejemplo, modo avión justo después de verificar) se entra igual y sale el aviso.

**Requisito de la rúbrica:** sensor adicional (cámara) y edición e inserción de datos;
refuerza F02.

## 2. Historial de cambios

| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-17 | Primera versión: foto de perfil opcional en el registro, subida tras verificar el código | Marcos (con IA, Opus) |
| 2026-12-17 | Hecho por DeepSeek (revisado por Opus, que añadió entrar en la app si el registro se recrea con la sesión ya iniciada) y **probado** en un móvil real contra el servidor | Marcos (con IA, Opus) |
