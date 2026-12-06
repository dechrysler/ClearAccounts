package es.upm.clearaccounts.backend.auth;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;

import es.upm.clearaccounts.backend.user.User;

/**
 * Firma los JWT (HS256) que se entregan al registrarse y al iniciar sesión. La
 * verificación la hace el {@code JwtDecoder} de {@code SecurityConfig} con la misma clave
 * ({@link #secretKey()}).
 */
@Service
public class JwtService {

    /** Valor del claim {@code iss}; el verificador exige este mismo. */
    public static final String ISSUER = "clearaccounts";

    /**
     * HS256 exige una clave de al menos 256 bits = 32 bytes (RFC 7518 §3.2); con menos,
     * el arranque se para con un mensaje claro.
     */
    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final JwtEncoder encoder;
    private final long expirationDays;

    /**
     * Prepara la clave y el firmador.
     *
     * @param secret         {@code JWT_SECRET}. El texto se usa tal cual como bytes (UTF-8): no
     *                       se decodifica el Base64, así que una clave de 64 caracteres son 64
     *                       bytes.
     * @param expirationDays días de validez del token.
     */
    public JwtService(@Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-days}") long expirationDays) {
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("app.jwt.secret (JWT_SECRET) debe tener al menos "
                    + MIN_SECRET_BYTES + " bytes; ahora tiene " + secretBytes.length
                    + ". Genera una clave más larga antes de arrancar el servidor");
        }
        this.key = new SecretKeySpec(secretBytes, "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(key));
        this.expirationDays = expirationDays;
    }

    /**
     * Firma un token para el usuario con {@code iss}, {@code sub} (su id), {@code email},
     * {@code iat} y {@code exp}.
     *
     * @param user usuario ya guardado (con id).
     * @return el token {@code header.payload.firma}.
     */
    public String generateToken(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(user.getId()))
                .claim("email", user.getEmail())
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofDays(expirationDays)))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /**
     * Clave HS256, para construir el verificador con la misma. No sale del backend.
     *
     * @return la clave.
     */
    public SecretKey secretKey() {
        return key;
    }

}
