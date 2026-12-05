# Sesión y token cifrado (Android Keystore)

Sesión 8a (SharedPreferences) + la regla del profesor «no debemos guardar contraseñas o tokens secretos en texto claro». Requisito opcional «Login con check para mantener al usuario logado» (1 punto). Reglas: especificación 6.13.

## TokenCipher

```java
/**
 * Cifra y descifra el token de sesión con una clave AES guardada en el Android Keystore.
 * La clave nunca sale del dispositivo; en SharedPreferences solo se guarda el texto cifrado.
 */
public final class TokenCipher {
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "clearaccounts_session_key";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    private TokenCipher() { }

    /** Devuelve "iv:datos" en Base64. */
    public static String encrypt(String plainText) throws GeneralSecurityException, IOException {
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey()); // el Keystore genera un IV nuevo cada vez
        byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + ":"
                + Base64.encodeToString(encrypted, Base64.NO_WRAP);
    }

    public static String decrypt(String stored) throws GeneralSecurityException, IOException {
        String[] parts = stored.split(":");
        if (parts.length != 2) throw new GeneralSecurityException("Formato inválido");
        byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
        byte[] data = Base64.decode(parts[1], Base64.NO_WRAP);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(data), StandardCharsets.UTF_8);
    }

    private static SecretKey getOrCreateKey() throws GeneralSecurityException, IOException {
        KeyStore keyStore = KeyStore.getInstance(KEYSTORE);
        keyStore.load(null);
        if (keyStore.containsAlias(KEY_ALIAS)) {
            return ((KeyStore.SecretKeyEntry) keyStore.getEntry(KEY_ALIAS, null)).getSecretKey();
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return generator.generateKey();
    }
}
```

## SessionManager

```java
/**
 * Sesión del usuario: el token vive en memoria y, si se marcó «Mantener sesión iniciada»,
 * también cifrado en SharedPreferences para la próxima vez que se abra la app.
 */
public final class SessionManager {
    private static final String TAG = "SessionManager";
    private static final String PREFS_NAME = "session_prefs";
    private static final String KEY_TOKEN = "encrypted_token";
    private static final String KEY_USER_ID = "user_id";
    private static SessionManager instance;

    private final SharedPreferences prefs;
    private String token;     // en memoria: se pierde al cerrar la app del todo
    private long userId = -1;

    /** Se llama una vez, en ClearAccountsApp.onCreate(). */
    public static void init(Context context) {
        instance = new SessionManager(context.getApplicationContext());
    }

    public static SessionManager getInstance() {
        return instance;
    }

    private SessionManager(Context context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /** Tras el login o el registro. Con remember = true, el token se guarda cifrado. */
    public synchronized void startSession(String token, long userId, boolean remember) {
        this.token = token;
        this.userId = userId;
        if (!remember) {
            prefs.edit().clear().apply();
            return;
        }
        try {
            prefs.edit()
                    .putString(KEY_TOKEN, TokenCipher.encrypt(token))
                    .putLong(KEY_USER_ID, userId)
                    .apply(); // apply() es asíncrono; commit() bloquearía (sesión 8a)
        } catch (GeneralSecurityException | IOException e) {
            Log.e(TAG, "No se pudo guardar la sesión cifrada", e); // la sesión sigue en memoria
        }
    }

    /** Token actual o null. Si solo está guardado (app reabierta), lo descifra. */
    @Nullable
    public synchronized String getToken() {
        if (token == null && prefs.contains(KEY_TOKEN)) {
            try {
                token = TokenCipher.decrypt(prefs.getString(KEY_TOKEN, ""));
                userId = prefs.getLong(KEY_USER_ID, -1);
            } catch (GeneralSecurityException | IOException | IllegalArgumentException e) {
                Log.e(TAG, "La sesión guardada no se puede leer: se borra", e);
                prefs.edit().clear().apply();
            }
        }
        return token;
    }

    public synchronized boolean hasSession() {
        return getToken() != null;
    }

    public synchronized long getUserId() {
        getToken();
        return userId;
    }

    /** Borra la sesión. El resto de la limpieza (BD, imágenes, jobs, notificaciones) lo hace quien cierra la sesión. */
    public synchronized void clear() {
        token = null;
        userId = -1;
        prefs.edit().clear().apply();
    }
}
```

## Application

```java
public class ClearAccountsApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        SessionManager.init(this);
        new NotificationHandler(this); // crea los canales de notificación
    }
}
```

En el manifest: `<application android:name=".ClearAccountsApp" …>`.

## LoginActivity: entrar directamente si hay sesión

```java
@Override
protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    if (SessionManager.getInstance().hasSession()) {
        startActivity(new Intent(this, MainActivity.class));
        finish(); // que «atrás» no vuelva al login
        return;
    }
    setContentView(R.layout.activity_login);
    // … formulario
}
```

## Excluir la sesión de las copias de seguridad

La clave del Keystore no se copia a otro móvil, así que un token restaurado no se podría descifrar. En `res/xml/data_extraction_rules.xml` (Android 12+):

```xml
<data-extraction-rules>
    <cloud-backup>
        <exclude domain="sharedpref" path="session_prefs.xml" />
    </cloud-backup>
    <device-transfer>
        <exclude domain="sharedpref" path="session_prefs.xml" />
    </device-transfer>
</data-extraction-rules>
```

Y en `res/xml/backup_rules.xml` (Android 11):

```xml
<full-backup-content>
    <exclude domain="sharedpref" path="session_prefs.xml" />
</full-backup-content>
```
