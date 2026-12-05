# Compartir texto e imágenes

Sesión 4 («Intent filter y compartir») y página «Intent compartir». Requisito mínimo «compartir datos de texto» y opcional «compartir contenido multimedia» (1 punto). Textos que se comparten: especificación 6.10.

## Texto

```java
/** Abre el selector del sistema (WhatsApp, Gmail…) para compartir un texto. */
private void shareText(String text) {
    Intent send = new Intent();
    send.setAction(Intent.ACTION_SEND);
    send.putExtra(Intent.EXTRA_TEXT, text);
    send.setType("text/plain");
    startActivity(Intent.createChooser(send, null));
}
```

## Imagen (foto del ticket) con FileProvider

Otra app no puede leer los archivos privados de la nuestra. `FileProvider` crea una URI `content://` temporal y le da permiso de lectura solo a la app que recibe el Intent.

Manifest:

```xml
<application …>
    <provider
        android:name="androidx.core.content.FileProvider"
        android:authorities="${applicationId}.fileprovider"
        android:exported="false"
        android:grantUriPermissions="true">
        <meta-data
            android:name="android.support.FILE_PROVIDER_PATHS"
            android:resource="@xml/file_paths" />
    </provider>
</application>
```

`res/xml/file_paths.xml` (también lo usa la cámara):

```xml
<paths>
    <cache-path name="camera" path="camera/" />
    <cache-path name="shared" path="shared/" />
</paths>
```

Compartir: primero se copia la imagen de la caché del `ImageLoader` a `cache/shared/` con nombre `.jpg` (en segundo plano) y después:

```java
/** Comparte la foto del ticket. jpeg es el archivo ya copiado en cache/shared/. */
private void shareTicket(File jpeg, String text) {
    Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", jpeg);
    Intent send = new Intent(Intent.ACTION_SEND);
    send.setType("image/jpeg");
    send.putExtra(Intent.EXTRA_STREAM, uri);
    send.putExtra(Intent.EXTRA_TEXT, text);               // opcional: algunas apps lo muestran con la imagen
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); // la app receptora puede leer el archivo
    startActivity(Intent.createChooser(send, getString(R.string.share_ticket)));
}
```

`FileProvider` viene con AndroidX (`androidx.core`), que ya está en el proyecto: no es una dependencia nueva.
