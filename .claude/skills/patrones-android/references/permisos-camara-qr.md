# Permisos, cámara, galería y QR

Sesión 10 («Permisos interactivos») y página «getActivityResult — nuevo modo». Requisito opcional «sensor adicional» (cámara, 2 puntos).

## Por qué hay que pedir CAMERA siempre

La librería del QR (ZXing) añade el permiso `CAMERA` al manifest. Si una app declara `CAMERA` y no lo tiene concedido, abrir la cámara del sistema lanza `SecurityException`. Por eso, **antes de hacer una foto se pide `CAMERA`**, también antes de que exista el QR.

```xml
<uses-permission android:name="android.permission.CAMERA" />
```

## Hacer una foto (cámara del sistema)

```java
private Uri photoUri; // dónde dejará la cámara la foto

private final ActivityResultLauncher<Uri> takePictureLauncher =
        registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
            if (Boolean.TRUE.equals(success)) {
                showPhoto(photoUri);
            } else {
                Toast.makeText(this, R.string.action_cancelled, Toast.LENGTH_SHORT).show();
            }
        });

private final ActivityResultLauncher<String> cameraPermissionLauncher =
        registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (granted) launchCamera();
            else Toast.makeText(this, R.string.camera_permission_denied, Toast.LENGTH_LONG).show();
        });

/** Botón «Hacer foto». */
private void onTakePhotoClicked() {
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
        launchCamera();
    } else if (shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
        // El usuario ya lo denegó una vez: se explica para qué hace falta antes de volver a pedirlo
        new AlertDialog.Builder(this)
                .setMessage(R.string.camera_rationale)
                .setPositiveButton(android.R.string.ok, (d, w) -> cameraPermissionLauncher.launch(Manifest.permission.CAMERA))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    } else {
        cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
    }
}

private void launchCamera() {
    File dir = new File(getCacheDir(), "camera");
    if (!dir.exists() && !dir.mkdirs()) return;
    File file = new File(dir, "ticket_" + System.currentTimeMillis() + ".jpg");
    // La cámara es otra app: necesita una URI de FileProvider (ver compartir.md, file_paths.xml)
    photoUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
    takePictureLauncher.launch(photoUri);
}
```

Guarda `photoUri` en `onSaveInstanceState` y recupéralo en `onCreate`: si Android cierra la Activity mientras la cámara está abierta, sin eso se pierde la foto.

## Elegir de la galería (Photo Picker, sin permisos)

```java
private final ActivityResultLauncher<PickVisualMediaRequest> pickImageLauncher =
        registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
            if (uri != null) showPhoto(uri);
        });

private void onPickFromGalleryClicked() {
    pickImageLauncher.launch(new PickVisualMediaRequest.Builder()
            .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
            .build());
}
```

En ambos casos, antes de subir la foto: `ImageRepository.getInstance(context).upload(uri, callback)` en segundo plano, que reduce la foto a 1280 px, la comprime en JPEG y la envía con `POST /api/images` (ver imagenes.md).

## QR (F18) con ZXing

Dependencia aprobada: `com.journeyapps:zxing-android-embedded:4.3.0` (trae `com.google.zxing:core`).

Escanear:

```java
private final ActivityResultLauncher<ScanOptions> qrLauncher =
        registerForActivityResult(new ScanContract(), result -> {
            if (result.getContents() == null) return; // cancelado
            String code = extractInviteCode(result.getContents());
            if (code != null) joinGroup(code);
            else Toast.makeText(this, R.string.invalid_qr, Toast.LENGTH_SHORT).show();
        });

private void onScanQrClicked() {
    ScanOptions options = new ScanOptions();
    options.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
    options.setPrompt(getString(R.string.scan_qr_prompt));
    options.setBeepEnabled(false);
    options.setOrientationLocked(true);
    qrLauncher.launch(options); // la librería pide el permiso CAMERA por su cuenta
}

/** El QR puede llevar solo el código o un enlace que termina en el código (especificación 6.8). */
@Nullable
private static String extractInviteCode(String text) {
    Matcher m = Pattern.compile("(\\d{6})$").matcher(text.trim());
    return m.find() ? m.group(1) : null;
}
```

Para que el escáner salga en vertical, en el manifest (con `xmlns:tools` en la etiqueta `<manifest>`):

```xml
<activity
    android:name="com.journeyapps.barcodescanner.CaptureActivity"
    android:screenOrientation="portrait"
    tools:replace="screenOrientation" />
```

Generar el QR de un grupo:

```java
try {
    Bitmap qr = new BarcodeEncoder().encodeBitmap(inviteCode, BarcodeFormat.QR_CODE, 600, 600);
    imageView.setImageBitmap(qr);
} catch (WriterException e) {
    Log.e(TAG, "No se pudo generar el QR", e);
}
```

En el emulador no hay cámara física: para probar el QR hace falta un móvil real (o escribir el código a mano).
