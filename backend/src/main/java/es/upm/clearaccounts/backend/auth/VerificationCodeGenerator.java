package es.upm.clearaccounts.backend.auth;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

/**
 * Genera el código aleatorio de 6 dígitos que se envía por correo al registrarse.
 *
 * <p>Existe para tener en un solo sitio la parte delicada: usar {@link SecureRandom}, que
 * es un generador aleatorio criptográficamente seguro (a diferencia de {@code Math.random},
 * cuyos resultados se pueden predecir). Si un atacante pudiera adivinar los códigos, podría
 * confirmar registros ajenos.</p>
 *
 * <p>Antes se llamaba {@code TokenGenerator}; se renombró porque ya solo genera códigos de
 * verificación: los tokens de acceso son JWT y los firma {@link JwtService}.</p>
 */
// @Component registra la clase como "componente" de Spring: se crea una sola instancia
// (singleton) y se inyecta donde se pida, igual que @Service pero sin significado de capa.
@Component
public class VerificationCodeGenerator {

    /**
     * Generador aleatorio seguro, compartido por toda la aplicación y creado una sola vez.
     * SecureRandom es seguro para usarse desde varios hilos a la vez.
     */
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Rango del código: de 0 a 999999 (se rellena con ceros a la izquierda). */
    private static final int CODE_BOUND = 1_000_000;

    /**
     * Genera un código de verificación de 6 dígitos.
     *
     * <p>Se guarda en la base de datos **hasheado** con BCrypt, igual que una contraseña,
     * para que quien lea la base de datos no pueda usar los códigos de nadie.</p>
     *
     * @return texto de exactamente 6 dígitos, con ceros a la izquierda si hace falta.
     */
    public String newCode() {
        // nextInt(1_000_000) devuelve 0..999999; "%06d" lo rellena a 6 cifras ("42" → "000042").
        return String.format("%06d", RANDOM.nextInt(CODE_BOUND));
    }

}