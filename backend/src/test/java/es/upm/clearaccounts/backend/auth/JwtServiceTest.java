package es.upm.clearaccounts.backend.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.util.ReflectionTestUtils;

import es.upm.clearaccounts.backend.security.SecurityConfig;
import es.upm.clearaccounts.backend.user.User;

/**
 * Tests de {@link JwtService} contra el verificador real de {@link SecurityConfig}: el
 * token lleva los datos correctos, caduca y no se puede falsificar con otra clave. Los
 * claims raros se prueban en {@code JwtDecoderValidationTest}.
 */
class JwtServiceTest {

    private static final String SECRET = "clave-de-prueba-para-los-tests-de-jwt-123456";
    private static final String OTHER_SECRET = "otra-clave-totalmente-distinta-para-probar-7890";

    /** Un token generado se acepta y trae {@code sub}, {@code email}, {@code iss} y ~30 días. */
    @Test
    void generatedTokenContainsExpectedClaims() {
        JwtService jwtService = new JwtService(SECRET, 30);

        String token = jwtService.generateToken(userWithId(42L));

        assertEquals(3, token.split("\\.").length);
        Jwt jwt = new SecurityConfig().jwtDecoder(jwtService).decode(token);
        assertEquals("42", jwt.getSubject());
        assertEquals("ana@example.com", jwt.getClaimAsString("email"));
        assertEquals("clearaccounts", jwt.getClaimAsString("iss"));
        long days = Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()).toDays();
        assertTrue(days >= 29 && days <= 30, "La caducidad debería ser de unos 30 días: " + days);
    }

    /** Un token firmado con otra clave se rechaza. */
    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        JwtService ours = new JwtService(SECRET, 30);
        String forged = new JwtService(OTHER_SECRET, 30).generateToken(userWithId(42L));

        assertThrows(JwtException.class, () -> new SecurityConfig().jwtDecoder(ours).decode(forged));
    }

    /** Un token caducado se rechaza: se verifica con el reloj 31 días por delante. */
    @Test
    void expiredTokenIsRejected() {
        JwtService jwtService = new JwtService(SECRET, 30);
        String token = jwtService.generateToken(userWithId(42L));

        JwtTimestampValidator validator = new JwtTimestampValidator(Duration.ZERO);
        validator.setClock(Clock.offset(Clock.systemUTC(), Duration.ofDays(31)));
        NimbusJwtDecoder decoder = (NimbusJwtDecoder) new SecurityConfig().jwtDecoder(jwtService);
        decoder.setJwtValidator(validator);

        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    /** Una clave de menos de 32 bytes impide arrancar con un mensaje que lo dice. */
    @Test
    void shortSecretFailsWithClearMessage() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> new JwtService("demasiado-corta", 30));

        assertTrue(error.getMessage().contains("32"));
    }

    /** Usuario con id: la entidad no tiene setter (lo pone la base de datos), así que se usa reflexión. */
    private static User userWithId(long id) {
        User user = new User("Ana", "ana@example.com", "hash-de-prueba");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

}
