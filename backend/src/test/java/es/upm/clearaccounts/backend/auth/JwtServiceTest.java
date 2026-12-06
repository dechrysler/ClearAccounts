package es.upm.clearaccounts.backend.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.util.ReflectionTestUtils;

import es.upm.clearaccounts.backend.security.SecurityConfig;
import es.upm.clearaccounts.backend.user.User;

/**
 * Tests de {@link JwtService}: comprueban que el token contiene los datos correctos, que
 * caduca y que no se puede falsificar con otra clave.
 *
 * <p>No arrancan Spring: se crea el servicio a mano con una clave de prueba y se verifica
 * el token con el mismo {@code JwtDecoder} de {@code SecurityConfig}. Las comprobaciones
 * de los claims ({@code iss}, {@code exp}, {@code sub}) están en
 * {@code JwtDecoderValidationTest}.</p>
 */
class JwtServiceTest {

    /** Clave de prueba de más de 32 bytes (solo para los tests). */
    private static final String SECRET = "clave-de-prueba-para-los-tests-de-jwt-123456";

    /** Otra clave distinta, para comprobar que una firma ajena se rechaza. */
    private static final String OTHER_SECRET = "otra-clave-totalmente-distinta-para-probar-7890";

    /**
     * Un token generado se decodifica con la misma clave y trae {@code sub}, {@code email},
     * {@code iss} y una caducidad de unos 30 días.
     */
    @Test
    void generatedTokenContainsExpectedClaims() {
        JwtService jwtService = new JwtService(SECRET, 30);
        User user = new User("Ana", "ana@example.com", "hash-de-prueba");
        // La entidad no tiene setter de id (lo pone la base de datos); en el test se rellena
        // con reflexión para que el claim "sub" no sea null.
        ReflectionTestUtils.setField(user, "id", 42L);

        String token = jwtService.generateToken(user);

        // Un JWT tiene siempre tres partes separadas por puntos.
        assertEquals(3, token.split("\\.").length);

        Jwt jwt = decoderFor(jwtService).decode(token);
        assertEquals("42", jwt.getSubject());
        assertEquals("ana@example.com", jwt.getClaimAsString("email"));
        assertEquals("clearaccounts", jwt.getClaimAsString("iss"));

        // iat y exp se guardan con precisión de segundos, así que se tolera 1 día de margen.
        long days = Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()).toDays();
        assertTrue(days >= 29 && days <= 30, "La caducidad debería ser de unos 30 días: " + days);
    }

    /**
     * Un token firmado con otra clave no se acepta con la nuestra: la firma no cuadra.
     */
    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        JwtService ours = new JwtService(SECRET, 30);
        JwtService attacker = new JwtService(OTHER_SECRET, 30);
        User user = new User("Ana", "ana@example.com", "hash-de-prueba");
        ReflectionTestUtils.setField(user, "id", 42L);

        String forged = attacker.generateToken(user);

        assertThrows(JwtException.class, () -> decoderFor(ours).decode(forged));
    }

    /**
     * Un token ya caducado se rechaza. Como el constructor de claims no deja poner una
     * caducidad anterior a la emisión, el token se genera normal y se verifica con un reloj
     * desplazado 31 días hacia el futuro (es como si lo comprobáramos un mes después).
     */
    @Test
    void expiredTokenIsRejected() {
        JwtService jwtService = new JwtService(SECRET, 30);
        User user = new User("Ana", "ana@example.com", "hash-de-prueba");
        ReflectionTestUtils.setField(user, "id", 42L);
        String token = jwtService.generateToken(user);

        // Validador de fechas con el reloj 31 días por delante (sin margen de reloj).
        JwtTimestampValidator validator = new JwtTimestampValidator(Duration.ZERO);
        validator.setClock(Clock.offset(Clock.systemUTC(), Duration.ofDays(31)));
        NimbusJwtDecoder decoder = (NimbusJwtDecoder) decoderFor(jwtService);
        decoder.setJwtValidator(validator);

        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    /**
     * Una clave de menos de 32 bytes impide arrancar: el mensaje lo explica.
     */
    @Test
    void shortSecretFailsWithClearMessage() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> new JwtService("demasiado-corta", 30));

        assertTrue(error.getMessage().contains("32"));
    }

    /**
     * Devuelve el mismo verificador que usa la aplicación (el bean de
     * {@link SecurityConfig}, con todos sus validadores), con la clave del servicio.
     *
     * @param jwtService servicio con la clave.
     * @return un decodificador HS256.
     */
    private JwtDecoder decoderFor(JwtService jwtService) {
        // Un método @Bean es un método normal de Java: se puede llamar sin arrancar Spring.
        return new SecurityConfig().jwtDecoder(jwtService);
    }

}
