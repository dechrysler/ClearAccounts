package es.upm.clearaccounts.backend.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import es.upm.clearaccounts.backend.common.ApiException;
import es.upm.clearaccounts.backend.mail.EmailService;
import es.upm.clearaccounts.backend.user.User;
import es.upm.clearaccounts.backend.user.UserRepository;

/**
 * Tests de las reglas de {@link AuthService} sin Spring ni base de datos: los repositorios,
 * el correo y el firmador de JWT son mocks, y BCrypt es el real (envuelto en un
 * {@code spy} para poder comprobar a qué se llama).
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String EMAIL = "ana@example.com";
    private static final long FIVE_MINUTES = 5 * 60 * 1000L;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PendingRegistrationRepository pendingRegistrationRepository;

    @Mock
    private JwtService jwtService;

    @Mock
    private EmailService emailService;

    private final PasswordEncoder passwordEncoder = spy(new BCryptPasswordEncoder());

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, pendingRegistrationRepository, passwordEncoder,
                jwtService, emailService);
    }

    /** Un correo que ya tiene cuenta da 409 {@code EMAIL_TAKEN} sin tocar nada más. */
    @Test
    void registerWithExistingEmailThrowsEmailTaken() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(true);

        ApiException error = assertThrows(ApiException.class,
                () -> authService.register(new RegisterRequest("Ana", EMAIL, "Secreta123")));

        assertEquals("EMAIL_TAKEN", error.getCode());
        assertEquals(409, error.getStatus().value());
        verifyNoInteractions(pendingRegistrationRepository, emailService);
    }

    /** El registro guarda hashes (nunca la contraseña ni el código en claro) y envía el código. */
    @Test
    void registerSavesHashedPendingAndSendsCode() {
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.empty());

        MessageResponse response = authService.register(
                new RegisterRequest("  Ana  ", " ANA@Example.com ", "Secreta123"));

        assertEquals("Te hemos enviado un código a tu correo", response.message());
        PendingRegistration saved = savedPending();
        assertEquals("Ana", saved.getName());
        assertEquals(EMAIL, saved.getEmail());
        assertTrue(passwordEncoder.matches("Secreta123", saved.getPasswordHash()));
        assertEquals(0, saved.getFailedAttempts());
        assertEquals(0, saved.getResendCount());
        assertTrue(saved.getCodeExpiresAt() > System.currentTimeMillis());
        assertTrue(saved.getLastSentAt() > 0);

        String code = sentCode();
        assertEquals(6, code.length());
        assertFalse(saved.getCodeHash().contains(code));
        assertTrue(passwordEncoder.matches(code, saved.getCodeHash()));
    }

    /** Pasados 60 s, volver a registrarse reutiliza la misma fila y la deja como nueva. */
    @Test
    void registerOverExistingPendingAfterWaitResetsRow() {
        PendingRegistration old = pending("111111", "OldPass123", 2, FIVE_MINUTES);
        old.setLastSentAt(System.currentTimeMillis() - 61_000L);
        old.setResendCount(1);
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(old));

        authService.register(new RegisterRequest("NewName", EMAIL, "NewPass456"));

        PendingRegistration saved = savedPending();
        assertSame(old, saved);
        assertEquals("NewName", saved.getName());
        assertTrue(passwordEncoder.matches("NewPass456", saved.getPasswordHash()));
        assertEquals(0, saved.getFailedAttempts());
        assertEquals(0, saved.getResendCount());
        assertTrue(passwordEncoder.matches(sentCode(), saved.getCodeHash()));
    }

    /** Antes de 60 s, volver a registrarse da 429 con los segundos que faltan y no envía nada. */
    @Test
    void registerOverExistingPendingBeforeWaitThrowsTooManyRequests() {
        PendingRegistration old = pending("111111", "Secreta123", 0, FIVE_MINUTES);
        old.setLastSentAt(System.currentTimeMillis() - 10_000L);
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(old));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.register(new RegisterRequest("Ana", EMAIL, "OtraClave999")));

        assertEquals("TOO_MANY_REQUESTS", error.getCode());
        assertEquals(429, error.getStatus().value());
        assertEquals("Espera 50 segundos antes de pedir otro código", error.getMessage());
        verify(pendingRegistrationRepository, never()).save(any());
        verifyNoInteractions(emailService);
    }

    /**
     * Bypass corregido: tras 5 códigos fallidos la fila NO se borra (conserva
     * {@code lastSentAt}), así que un {@code /register} inmediato sigue dando 429 y no envía
     * otro correo.
     */
    @Test
    void fiveWrongCodesThenImmediateRegisterIsStillRateLimited() {
        PendingRegistration row = pending("123456", "Secreta123", 0, FIVE_MINUTES);
        row.setLastSentAt(System.currentTimeMillis());
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(row));

        for (int i = 0; i < 5; i++) {
            assertThrows(ApiException.class,
                    () -> authService.verify(new VerifyRequest(EMAIL, "000000", "Secreta123")));
        }
        ApiException error = assertThrows(ApiException.class,
                () -> authService.register(new RegisterRequest("Ana", EMAIL, "Secreta123")));

        assertEquals("TOO_MANY_REQUESTS", error.getCode());
        verify(pendingRegistrationRepository, never()).delete(any());
        verifyNoInteractions(emailService);
    }

    /** Código y contraseña correctos: crea el usuario, borra la fila y devuelve el JWT. */
    @Test
    void verifyWithCorrectCodeAndPasswordCreatesUserAndReturnsJwt() {
        PendingRegistration row = pending("123456", "Secreta123", 0, FIVE_MINUTES);
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(row));
        when(jwtService.generateToken(any(User.class))).thenReturn("cabecera.payload.firma");

        AuthResponse response = authService.verify(new VerifyRequest(EMAIL, "123456", "Secreta123"));

        assertEquals("cabecera.payload.firma", response.token());
        assertEquals(EMAIL, response.user().email());
        assertEquals("Ana", response.user().name());
        verify(userRepository).saveAndFlush(any(User.class));
        verify(pendingRegistrationRepository).delete(row);
    }

    /**
     * Secuestro previo: el código es correcto pero la contraseña no es la de la fila. Da
     * {@code REGISTRATION_MISMATCH}, borra la fila, no crea el usuario y no cuenta como intento.
     */
    @Test
    void verifyWithCorrectCodeButWrongPasswordThrowsRegistrationMismatch() {
        PendingRegistration row = pending("123456", "DelAtacante1", 0, FIVE_MINUTES);
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(row));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest(EMAIL, "123456", "DeLaVictima1")));

        assertEquals("REGISTRATION_MISMATCH", error.getCode());
        assertEquals(400, error.getStatus().value());
        verify(pendingRegistrationRepository).delete(row);
        assertEquals(0, row.getFailedAttempts());
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(jwtService);
    }

    /** Un código incorrecto guarda el intento y dice cuántos quedan. */
    @Test
    void verifyWithWrongCodeSavesAttempt() {
        PendingRegistration row = pending("123456", "Secreta123", 0, FIVE_MINUTES);
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(row));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest(EMAIL, "000000", "Secreta123")));

        assertEquals("WRONG_CODE", error.getCode());
        assertEquals("Código incorrecto. Te quedan 4 intentos", error.getMessage());
        assertEquals(1, savedPending().getFailedAttempts());
        verifyNoInteractions(jwtService);
    }

    /** El quinto fallo deja la fila agotada (no la borra) y responde {@code CODE_EXPIRED}. */
    @Test
    void verifyWithFifthWrongCodeExhaustsRowWithoutDeleting() {
        PendingRegistration row = pending("123456", "Secreta123", 4, FIVE_MINUTES);
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(row));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest(EMAIL, "000000", "Secreta123")));

        assertEquals("CODE_EXPIRED", error.getCode());
        assertEquals("Has agotado los 5 intentos. Vuelve a registrarte para recibir un código nuevo",
                error.getMessage());
        assertEquals(5, savedPending().getFailedAttempts());
        verify(pendingRegistrationRepository, never()).delete(any());
    }

    /** Con la fila agotada, ni siquiera el código correcto vale: {@code CODE_EXPIRED}. */
    @Test
    void verifyOnExhaustedRowExpiresWithoutDeleting() {
        PendingRegistration row = pending("123456", "Secreta123", 5, FIVE_MINUTES);
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(row));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest(EMAIL, "123456", "Secreta123")));

        assertEquals("CODE_EXPIRED", error.getCode());
        verify(pendingRegistrationRepository, never()).delete(any());
        verify(userRepository, never()).saveAndFlush(any());
    }

    /** Un código caducado responde {@code CODE_EXPIRED} y la fila se queda. */
    @Test
    void verifyWithExpiredCodeExpiresWithoutDeleting() {
        PendingRegistration row = pending("123456", "Secreta123", 0, -1000L);
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(row));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest(EMAIL, "123456", "Secreta123")));

        assertEquals("CODE_EXPIRED", error.getCode());
        verify(pendingRegistrationRepository, never()).delete(any());
    }

    /** Sin fila pendiente: {@code CODE_EXPIRED}. */
    @Test
    void verifyWithoutPendingRegistrationExpires() {
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest(EMAIL, "123456", "Secreta123")));

        assertEquals("CODE_EXPIRED", error.getCode());
    }

    /** Si el correo ya tiene cuenta, 409 {@code EMAIL_TAKEN} sin mirar la fila pendiente. */
    @Test
    void verifyWithEmailAlreadyInUsersThrowsEmailTaken() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(true);

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest(EMAIL, "123456", "Secreta123")));

        assertEquals("EMAIL_TAKEN", error.getCode());
        verifyNoInteractions(pendingRegistrationRepository);
    }

    /**
     * Carrera de dos {@code verify}: el INSERT choca con el UNIQUE. Se responde 409
     * {@code EMAIL_TAKEN} y se marca la transacción para deshacer. Fuera de Spring no hay
     * transacción, así que se simula la de {@code TransactionAspectSupport}.
     */
    @Test
    void verifyRaceOnUniqueEmailThrowsEmailTakenAndRollsBack() {
        PendingRegistration row = pending("123456", "Secreta123", 0, FIVE_MINUTES);
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(row));
        when(userRepository.saveAndFlush(any(User.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key users.email"));
        TransactionStatus transaction = mock(TransactionStatus.class);

        try (MockedStatic<TransactionAspectSupport> tx = mockStatic(TransactionAspectSupport.class)) {
            tx.when(TransactionAspectSupport::currentTransactionStatus).thenReturn(transaction);

            ApiException error = assertThrows(ApiException.class,
                    () -> authService.verify(new VerifyRequest(EMAIL, "123456", "Secreta123")));

            assertEquals("EMAIL_TAKEN", error.getCode());
            assertEquals(409, error.getStatus().value());
        }
        verify(transaction).setRollbackOnly();
        verify(pendingRegistrationRepository, never()).delete(any());
        verifyNoInteractions(jwtService);
    }

    /** Reenviar no reinicia los intentos, pero cambia el código, renueva la caducidad y suma uno. */
    @Test
    void resendDoesNotResetFailedAttempts() {
        PendingRegistration row = pending("123456", "Secreta123", 3, 1000L);
        row.setLastSentAt(System.currentTimeMillis() - 61_000L);
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(row));

        MessageResponse response = authService.resend(new ResendCodeRequest(EMAIL));

        assertEquals("Te hemos enviado un nuevo código a tu correo", response.message());
        assertEquals(3, row.getFailedAttempts());
        assertEquals(1, row.getResendCount());
        assertTrue(row.getCodeExpiresAt() > System.currentTimeMillis() + 4 * 60 * 1000L);
        assertTrue(passwordEncoder.matches(sentCode(), row.getCodeHash()));
    }

    /** Reenviar antes de 60 s da 429 y no envía nada. */
    @Test
    void resendBeforeWaitThrowsTooManyRequests() {
        PendingRegistration row = pending("123456", "Secreta123", 0, 1000L);
        row.setLastSentAt(System.currentTimeMillis() - 10_000L);
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(row));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.resend(new ResendCodeRequest(EMAIL)));

        assertEquals("TOO_MANY_REQUESTS", error.getCode());
        assertEquals("Espera 50 segundos antes de pedir otro código", error.getMessage());
        verifyNoInteractions(emailService);
    }

    /** Tras 3 reenvíos, el siguiente da {@code CODE_EXPIRED} antes que el 429, y la fila se queda. */
    @Test
    void resendAfterMaxResendsExpiresWithoutDeleting() {
        PendingRegistration row = pending("123456", "Secreta123", 0, 1000L);
        row.setLastSentAt(System.currentTimeMillis() - 10_000L);
        row.setResendCount(3);
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(row));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.resend(new ResendCodeRequest(EMAIL)));

        assertEquals("CODE_EXPIRED", error.getCode());
        assertEquals("Has pedido demasiados códigos. Vuelve a registrarte", error.getMessage());
        verify(pendingRegistrationRepository, never()).delete(any());
        verifyNoInteractions(emailService);
    }

    /** Con los intentos agotados tampoco se puede pedir otro código. */
    @Test
    void resendOnExhaustedRowExpires() {
        PendingRegistration row = pending("123456", "Secreta123", 5, 1000L);
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.of(row));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.resend(new ResendCodeRequest(EMAIL)));

        assertEquals("CODE_EXPIRED", error.getCode());
        verifyNoInteractions(emailService);
    }

    /** Sin fila pendiente: {@code CODE_EXPIRED}. */
    @Test
    void resendWithoutPendingThrowsCodeExpired() {
        when(pendingRegistrationRepository.findById(EMAIL)).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class,
                () -> authService.resend(new ResendCodeRequest(EMAIL)));

        assertEquals("CODE_EXPIRED", error.getCode());
        verifyNoInteractions(emailService);
    }

    /** Login correcto: compara con BCrypt y firma el JWT. */
    @Test
    void loginWithCorrectCredentialsReturnsJwt() {
        User user = new User("Ana", EMAIL, passwordEncoder.encode("Secreta123"));
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(jwtService.generateToken(user)).thenReturn("un.jwt.firmado");

        AuthResponse response = authService.login(new LoginRequest(" ANA@Example.com ", "Secreta123"));

        assertEquals("un.jwt.firmado", response.token());
        assertEquals(EMAIL, response.user().email());
    }

    /** Contraseña mala: 401 {@code BAD_CREDENTIALS} y ningún JWT. */
    @Test
    void loginWithWrongPasswordThrowsBadCredentials() {
        User user = new User("Ana", EMAIL, passwordEncoder.encode("Secreta123"));
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.login(new LoginRequest(EMAIL, "OtraClave999")));

        assertEquals("BAD_CREDENTIALS", error.getCode());
        assertEquals(401, error.getStatus().value());
        verifyNoInteractions(jwtService);
    }

    /**
     * Correo inexistente: el mismo 401, y BCrypt se ejecuta igualmente (contra el hash
     * ficticio) para que el tiempo de respuesta no delate que el correo no existe.
     */
    @Test
    void loginWithUnknownEmailStillComparesWithDummyHash() {
        when(userRepository.findByEmail("nadie@example.com")).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class,
                () -> authService.login(new LoginRequest("nadie@example.com", "Secreta123")));

        assertEquals("BAD_CREDENTIALS", error.getCode());
        verify(passwordEncoder).matches(eq("Secreta123"), anyString());
        verifyNoInteractions(jwtService);
    }

    /** Fila pendiente con hashes BCrypt reales; {@code ttlMs} negativo = ya caducada. */
    private PendingRegistration pending(String code, String password, int failedAttempts, long ttlMs) {
        PendingRegistration row = new PendingRegistration(EMAIL);
        row.setName("Ana");
        row.setPasswordHash(passwordEncoder.encode(password));
        row.setCodeHash(passwordEncoder.encode(code));
        row.setCodeExpiresAt(System.currentTimeMillis() + ttlMs);
        row.setFailedAttempts(failedAttempts);
        return row;
    }

    /** Última fila pasada a {@code save}. */
    private PendingRegistration savedPending() {
        ArgumentCaptor<PendingRegistration> captor = ArgumentCaptor.forClass(PendingRegistration.class);
        verify(pendingRegistrationRepository, atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }

    /** Código que se ha mandado por correo. */
    private String sentCode() {
        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerificationCode(eq(EMAIL), codeCaptor.capture(), anyInt());
        return codeCaptor.getValue();
    }

}
