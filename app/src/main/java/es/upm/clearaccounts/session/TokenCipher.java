package es.upm.clearaccounts.session;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Cifra y descifra el token de sesión con una clave AES guardada en el Android Keystore.
 *
 * Por qué: el profesor insiste en no guardar tokens en texto claro. La clave vive dentro
 * del Keystore del sistema y nunca sale del dispositivo; en SharedPreferences solo se
 * guarda el texto ya cifrado, que sin esa clave no sirve de nada.
 */
public final class TokenCipher {

    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "clearaccounts_session_key";
    /** AES en modo GCM: cifra y además detecta si alguien ha modificado el texto cifrado. */
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;

    private TokenCipher() {
    }

    /**
     * Cifra un texto.
     *
     * @return "iv:datos" en Base64. El IV (vector de inicialización) es distinto en cada
     *         cifrado y hace falta para descifrar, por eso se guarda junto a los datos.
     */
    public static String encrypt(String plainText) throws GeneralSecurityException, IOException {
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        // El Keystore genera un IV aleatorio nuevo en cada init.
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey());
        byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + ":"
                + Base64.encodeToString(encrypted, Base64.NO_WRAP);
    }

    /** Descifra un texto producido por {@link #encrypt(String)}. */
    public static String decrypt(String stored) throws GeneralSecurityException, IOException {
        String[] parts = stored.split(":");
        if (parts.length != 2) {
            throw new GeneralSecurityException("Formato de token guardado no válido");
        }
        byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
        byte[] data = Base64.decode(parts[1], Base64.NO_WRAP);
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), new GCMParameterSpec(GCM_TAG_BITS, iv));
        return new String(cipher.doFinal(data), StandardCharsets.UTF_8);
    }

    /** Recupera la clave del Keystore o la crea la primera vez. */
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
