package es.upm.clearaccounts.backend.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.proc.SecurityContext;

import es.upm.clearaccounts.backend.auth.JwtService;
import es.upm.clearaccounts.backend.user.User;

/**
 * Tests de los validadores de claims del {@link JwtDecoder} de {@link SecurityConfig}.
 *
 * <p>Simulan a un atacante que <b>conoce la clave</b> (o a un error de programación) y
 * firma tokens correctamente pero con datos raros: otro emisor, sin caducidad, sin
 * usuario o con un usuario que no es un número. La firma es válida en todos, así que si
 * se rechazan es gracias a los validadores de claims. Se espera
 * {@link JwtValidationException}, que es la excepción de "firma bien, datos mal" (un fallo
 * de firma lanza otra distinta). En la aplicación real, cualquiera de ellas acaba en un
 * 401 {@code UNAUTHORIZED}.</p>
 *
 * <p>No arrancan Spring: se llama al método {@code jwtDecoder} directamente.</p>
 */
class JwtDecoderValidationTest {

    /** Clave de prueba de más de 32 bytes (solo para los tests). */
    private static final String SECRET = "clave-de-prueba-para-los-tests-de-jwt-123456";

    /** Servicio con la clave de prueba: firma los tokens buenos y presta la clave. */
    private final JwtService jwtService = new JwtService(SECRET, 30);

    /** El verificador real de la aplicación, con todos sus validadores. */
    private final JwtDecoder decoder = new SecurityConfig().jwtDecoder(jwtService);

    /**
     * Un token normal de {@link JwtService} (iss correcto, sub numérico y exp) se acepta.
     */
    @Test
    void acceptsTokenFromJwtService() {
        User user = new User("Ana", "ana@example.com", "hash-de-prueba");
        // La entidad no tiene setter de id (lo pone la base de datos): se rellena con reflexión.
        ReflectionTestUtils.setField(user, "id", 42L);

        Jwt jwt = decoder.decode(jwtService.generateToken(user));

        assertEquals("42", jwt.getSubject());
    }

    /**
     * Un token con otro emisor ({@code iss = "otro"}) se rechaza.
     */
    @Test
    void rejectsForeignIssuer() {
        String token = sign(validClaims().issuer("otro").build());

        assertThrows(JwtValidationException.class, () -> decoder.decode(token));
    }

    /**
     * Un token sin caducidad ({@code exp}) se rechaza: si no, valdría para siempre.
     */
    @Test
    void rejectsTokenWithoutExp() {
        String token = sign(JwtClaimsSet.builder()
                .issuer(JwtService.ISSUER)
                .subject("42")
                .issuedAt(Instant.now())
                .build());

        assertThrows(JwtValidationException.class, () -> decoder.decode(token));
    }

    /**
     * Un token con {@code sub = "abc"} se rechaza (antes acababa en un 500 al hacer
     * {@code Long.parseLong}).
     */
    @Test
    void rejectsNonNumericSubject() {
        String token = sign(validClaims().subject("abc").build());

        assertThrows(JwtValidationException.class, () -> decoder.decode(token));
    }

    /**
     * Un token sin {@code sub} (sin usuario) se rechaza.
     */
    @Test
    void rejectsTokenWithoutSubject() {
        String token = sign(JwtClaimsSet.builder()
                .issuer(JwtService.ISSUER)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .build());

        assertThrows(JwtValidationException.class, () -> decoder.decode(token));
    }

    /**
     * Claims de un token correcto (emisor nuestro, usuario 42, caduca en una hora), para
     * que cada test cambie solo lo que quiere probar.
     *
     * @return el constructor de claims ya relleno.
     */
    private JwtClaimsSet.Builder validClaims() {
        return JwtClaimsSet.builder()
                .issuer(JwtService.ISSUER)
                .subject("42")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600));
    }

    /**
     * Firma unos claims con HS256 y la MISMA clave que la aplicación, igual que haría
     * {@link JwtService}.
     *
     * @param claims datos del token.
     * @return el token {@code header.payload.firma}.
     */
    private String sign(JwtClaimsSet claims) {
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(
                new ImmutableSecret<SecurityContext>(jwtService.secretKey()));
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

}
