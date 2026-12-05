package es.upm.clearaccounts.backend.auth;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;

import es.upm.clearaccounts.backend.user.User;

/**
 * Crea los <b>JWT</b> (JSON Web Tokens) que identifican al usuario tras el registro o el
 * login.
 *
 * <p><b>¿Qué es un JWT?</b> Es un texto con tres partes separadas por puntos:
 * {@code header.payload.firma}. Cada parte va en Base64URL, así que cualquiera puede
 * <b>leer</b> el contenido (el id del usuario, su correo, cuándo caduca...), pero
 * <b>nadie puede modificarlo</b> sin la clave secreta: la tercera parte es una firma
 * calculada con el contenido y esa clave. Si alguien cambia un solo carácter del payload,
 * la firma deja de cuadrar y el servidor rechaza el token con 401. Es importante entender
 * que un JWT <b>no cifra</b>: solo garantiza que no ha sido manipulado.</p>
 *
 * <p><b>¿Qué es HS256?</b> Es el algoritmo de firma simétrico (HMAC-SHA256): la misma
 * clave secreta sirve para firmar y para verificar. Por eso la clave es un secreto del
 * servidor ({@code JWT_SECRET}) y nunca puede estar en la app Android.</p>
 *
 * <p>Este servicio solo <b>firma</b> tokens. La verificación la hace Spring Security con el
 * {@code JwtDecoder} que se configura en {@link es.upm.clearaccounts.backend.security.SecurityConfig}.</p>
 */
// @Service: componente de la capa de servicio. Spring lo crea una vez y lo inyecta donde se
// pida (AuthService para firmar los tokens).
@Service
public class JwtService {

    /** Emisor que se apunta en el claim {@code iss}: identifica a nuestro servidor. */
    private static final String ISSUER = "clearaccounts";

    /**
     * Longitud mínima de la clave en bytes. HS256 funciona mejor con claves de al menos
     * 256 bits (32 bytes); con menos, sería más fácil adivinarla por fuerza bruta.
     */
    private static final int MIN_SECRET_BYTES = 32;

    /** Clave simétrica con la que se firma y se verifica el token. */
    private final SecretKey key;

    /** Objeto de Spring Security que construye y firma el JWT. */
    private final JwtEncoder encoder;

    /** Días que dura el token (configurable con {@code app.jwt.expiration-days}). */
    private final long expirationDays;

    /**
     * Lee la clave y la duración de la configuración y prepara el firmador.
     *
     * @param secret         clave secreta (de {@code app.jwt.secret}, o de la variable de
     *                       entorno {@code JWT_SECRET} en el servidor).
     * @param expirationDays días de validez del token.
     */
    // @Value inyecta una propiedad de application.yml (o la variable de entorno que la
    // sustituye). Si la clave es demasiado corta, el arranque falla aquí con un mensaje
    // claro: es mejor que darse cuenta en producción de que el token se puede falsificar.
    public JwtService(@Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-days}") long expirationDays) {
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("app.jwt.secret (JWT_SECRET) debe tener al menos "
                    + MIN_SECRET_BYTES + " bytes; ahora tiene " + secretBytes.length
                    + ". Genera una clave más larga antes de arrancar el servidor");
        }
        // SecretKeySpec empaqueta los bytes en una clave para el algoritmo HmacSHA256, que es
        // la base de HS256.
        this.key = new SecretKeySpec(secretBytes, "HmacSHA256");
        // ImmutableSecret envuelve la clave para que Nimbus (la librería de JWT) la use.
        // NimbusJwtEncoder firma los tokens con ella.
        ImmutableSecret<SecurityContext> keySource = new ImmutableSecret<>(this.key);
        this.encoder = new NimbusJwtEncoder(keySource);
        this.expirationDays = expirationDays;
    }

    /**
     * Genera un JWT firmado para un usuario.
     *
     * <p>Claims (datos dentro del token):</p>
     * <ul>
     *   <li>{@code iss} = {@code "clearaccounts"}: quién lo emitió;</li>
     *   <li>{@code sub} = id del usuario en texto ({@code "7"}): a quién representa;</li>
     *   <li>{@code email} = correo del usuario (cómodo para depurar y para la app);</li>
     *   <li>{@code iat} = instante de emisión;</li>
     *   <li>{@code exp} = {@code iat} + días configurados (30 por defecto).</li>
     * </ul>
     *
     * @param user usuario ya guardado (tiene id) que acaba de registrarse o de entrar.
     * @return el token {@code header.payload.firma} listo para enviar a la app.
     */
    public String generateToken(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                // sub es siempre texto; el id es un Long, así que se convierte con valueOf.
                .subject(String.valueOf(user.getId()))
                .claim("email", user.getEmail())
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofDays(expirationDays)))
                .build();
        // La cabecera dice con qué algoritmo se firma. MacAlgorithm.HS256 = HMAC-SHA256.
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        // encode() aplica la firma y devuelve el objeto Jwt; getTokenValue() es el texto final.
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /**
     * Devuelve la clave simétrica para que la configuración de seguridad pueda construir el
     * verificador ({@code JwtDecoder}) con la misma clave. No sale del backend.
     *
     * @return la clave HS256.
     */
    public SecretKey secretKey() {
        return key;
    }

}
