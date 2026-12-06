package es.upm.clearaccounts.backend.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import es.upm.clearaccounts.backend.common.ApiException;
import es.upm.clearaccounts.backend.mail.EmailService;
import es.upm.clearaccounts.backend.security.AppUserDetails;
import es.upm.clearaccounts.backend.user.User;
import es.upm.clearaccounts.backend.user.UserRepository;

/**
 * Tests unitarios de {@link AuthService} con Mockito puro.
 *
 * <p>No arrancan Spring ni necesitan PostgreSQL: los repositorios, el correo, el
 * {@code AuthenticationManager} y el firmador de JWT son mocks (objetos falsos que solo
 * apuntan qué se les pide) y el codificador de contraseñas es el BCrypt real. Así se
 * comprueban las reglas del registro con código y del login en milisegundos y en cualquier
 * máquina, también en la CI.</p>
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    /** Repositorio falso de usuarios. */
    @Mock
    private UserRepository userRepository;

    /** Repositorio falso de registros pendientes. */
    @Mock
    private PendingRegistrationRepository pendingRegistrationRepository;

    /** Manager falso de Spring Security: simula que la contraseña es correcta o no. */
    @Mock
    private AuthenticationManager authenticationManager;

    /** Firmador falso de JWT: devuelve un texto fijo y no usa ninguna clave. */
    @Mock
    private JwtService jwtService;

    /** Servicio de correo falso: no envía nada, solo se comprueba que se le llama. */
    @Mock
    private EmailService emailService;

    /** Codificador BCrypt REAL, para comprobar de verdad hashes y coincidencias. */
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /** Generador real: sus valores son aleatorios, pero no dependen de nada externo. */
    private final VerificationCodeGenerator verificationCodeGenerator = new VerificationCodeGenerator();

    /** El servicio que se prueba, construido a mano con los mocks. */
    private AuthService authService;

    /**
     * Crea el servicio antes de cada test.
     */
    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, pendingRegistrationRepository,
                authenticationManager, passwordEncoder, verificationCodeGenerator, jwtService, emailService);
    }

    /**
     * Registrarse con un correo que ya está en {@code users} da 409 {@code EMAIL_TAKEN}.
     */
    @Test
    void registerWithExistingEmailThrowsEmailTaken() {
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(true);

        ApiException error = assertThrows(ApiException.class,
                () -> authService.register(new RegisterRequest("Ana", "ana@example.com", "Secreta123")));

        assertEquals("EMAIL_TAKEN", error.getCode());
        assertEquals(409, error.getStatus().value());
        // No debe haberse tocado ni la tabla de pendientes ni el correo.
        verifyNoInteractions(pendingRegistrationRepository, emailService);
    }

    /**
     * Registrarse bien guarda la pendiente con hashes (no en claro) y envía el código.
     */
    @Test
    void registerSavesHashedPendingAndSendsCode() {
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.empty());

        MessageResponse response = authService.register(
                new RegisterRequest("  Ana  ", " ANA@Example.com ", "Secreta123"));

        assertEquals("Te hemos enviado un código a tu correo", response.message());

        // Se captura la fila pendiente que se ha intentado guardar.
        ArgumentCaptor<PendingRegistration> pendingCaptor =
                ArgumentCaptor.forClass(PendingRegistration.class);
        verify(pendingRegistrationRepository).save(pendingCaptor.capture());
        PendingRegistration saved = pendingCaptor.getValue();

        // El nombre se recorta y el correo se normaliza a minúsculas.
        assertEquals("Ana", saved.getName());
        assertEquals("ana@example.com", saved.getEmail());
        // La contraseña no está en claro: es un hash BCrypt que valida con la original.
        assertFalse(saved.getPasswordHash().contains("Secreta123"));
        assertTrue(passwordEncoder.matches("Secreta123", saved.getPasswordHash()));
        // Se empieza con 0 intentos y el código caduca dentro de 5 minutos.
        assertEquals(0, saved.getFailedAttempts());
        assertTrue(saved.getCodeExpiresAt() > System.currentTimeMillis());
        // lastSentAt y resendCount inicializados.
        assertNotNull(saved.getLastSentAt());
        assertEquals(0, saved.getResendCount());

        // Se captura el código que viaja por correo y se comprueba que coincide con el hash.
        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerificationCode(eq("ana@example.com"), codeCaptor.capture());
        String code = codeCaptor.getValue();
        assertEquals(6, code.length());
        assertFalse(saved.getCodeHash().contains(code));
        assertTrue(passwordEncoder.matches(code, saved.getCodeHash()));
    }

    /**
     * Volver a registrarse cuando ya pasaron 60 s reutiliza la MISMA fila pendiente (la
     * clave es el correo) y la deja como nueva: datos nuevos, 0 intentos, 0 reenvíos y un
     * código nuevo.
     */
    @Test
    void registerOverExistingPendingAfterCooldownReusesRow() {
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        PendingRegistration oldPending = pendingWithCodeAndPassword("111111", "OldPass123", 2, 5 * 60 * 1000L);
        oldPending.setLastSentAt(System.currentTimeMillis() - 61 * 1000L); // hace 61 s
        oldPending.setResendCount(1);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(oldPending));

        MessageResponse response = authService.register(
                new RegisterRequest("NewName", "ana@example.com", "NewPass456"));

        assertEquals("Te hemos enviado un código a tu correo", response.message());

        ArgumentCaptor<PendingRegistration> captor = ArgumentCaptor.forClass(PendingRegistration.class);
        verify(pendingRegistrationRepository).save(captor.capture());
        PendingRegistration saved = captor.getValue();

        // Es el mismo objeto (misma fila), pero con los datos del registro nuevo.
        assertSame(oldPending, saved);
        assertEquals("NewName", saved.getName());
        assertTrue(passwordEncoder.matches("NewPass456", saved.getPasswordHash()));
        assertEquals(0, saved.getFailedAttempts());
        assertEquals(0, saved.getResendCount());
        // El hash guardado corresponde al código NUEVO que se ha enviado por correo.
        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerificationCode(eq("ana@example.com"), codeCaptor.capture());
        assertTrue(passwordEncoder.matches(codeCaptor.getValue(), saved.getCodeHash()));
    }

    /**
     * Volver a registrarse antes de 60 s da 429 {@code TOO_MANY_REQUESTS} (con los segundos
     * que faltan) y no envía ningún correo ni cambia la pendiente.
     */
    @Test
    void registerOverExistingPendingBeforeCooldownThrowsTooManyRequests() {
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        PendingRegistration oldPending = pendingWithCodeAndPassword("111111", "Secreta123", 0, 5 * 60 * 1000L);
        oldPending.setLastSentAt(System.currentTimeMillis() - 10 * 1000L); // hace 10 s
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(oldPending));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.register(new RegisterRequest("Ana", "ana@example.com", "OtraClave999")));

        assertEquals("TOO_MANY_REQUESTS", error.getCode());
        assertEquals(429, error.getStatus().value());
        // Faltan 50 s (60 - 10), redondeando hacia arriba.
        assertEquals("Espera 50 segundos antes de pedir otro código", error.getMessage());
        verify(pendingRegistrationRepository, never()).save(any(PendingRegistration.class));
        verifyNoInteractions(emailService);
    }

    /**
     * Verificar con el código correcto Y la contraseña correcta crea el usuario, borra la
     * pendiente y devuelve el JWT.
     */
    @Test
    void verifyWithCorrectCodeAndPasswordCreatesUserAndReturnsJwt() {
        PendingRegistration pending = pendingWithCodeAndPassword("123456", "Secreta123", 0, 5 * 60 * 1000L);
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));
        // saveAndFlush devuelve la misma entidad que recibe (como haría JPA).
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtService.generateToken(any(User.class))).thenReturn("cabecera.payload.firma");

        AuthResponse response = authService.verify(new VerifyRequest("ana@example.com", "123456", "Secreta123"));

        assertEquals("cabecera.payload.firma", response.token());
        assertEquals("ana@example.com", response.user().email());
        assertEquals("Ana", response.user().name());

        verify(userRepository).saveAndFlush(any(User.class));
        verify(pendingRegistrationRepository).delete(pending);
        verify(jwtService).generateToken(any(User.class));
    }

    /**
     * Escenario de secuestro previo de la cuenta: el código es correcto pero la contraseña
     * no es la de la pendiente (porque un atacante la sustituyó con la suya). Responde 400
     * {@code REGISTRATION_MISMATCH}, borra la pendiente, no crea el usuario y NO cuenta como
     * intento fallido.
     */
    @Test
    void verifyWithCorrectCodeButWrongPasswordThrowsRegistrationMismatch() {
        // La pendiente guarda la contraseña del "atacante".
        PendingRegistration pending = pendingWithCodeAndPassword("123456", "DelAtacante1", 0, 5 * 60 * 1000L);
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));

        // La víctima escribe el código que le ha llegado y SU contraseña.
        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest("ana@example.com", "123456", "DeLaVictima1")));

        assertEquals("REGISTRATION_MISMATCH", error.getCode());
        assertEquals(400, error.getStatus().value());
        assertEquals("Los datos no coinciden con el registro pendiente. Vuelve a registrarte", error.getMessage());
        verify(pendingRegistrationRepository).delete(pending);
        // No se guarda un intento fallido (save) ni se crea el usuario.
        assertEquals(0, pending.getFailedAttempts());
        verify(pendingRegistrationRepository, never()).save(any(PendingRegistration.class));
        verify(userRepository, never()).saveAndFlush(any(User.class));
        verifyNoInteractions(jwtService);
    }

    /**
     * Un código incorrecto suma un intento fallido y devuelve {@code WRONG_CODE} con los
     * intentos restantes (mensaje exacto).
     */
    @Test
    void verifyWithWrongCodeIncrementsAttempts() {
        PendingRegistration pending = pendingWithCodeAndPassword("123456", "Secreta123", 0, 5 * 60 * 1000L);
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest("ana@example.com", "000000", "Secreta123")));

        assertEquals("WRONG_CODE", error.getCode());
        assertEquals("Código incorrecto. Te quedan 4 intentos", error.getMessage());

        // Se guarda el intento (esto es lo que se perdería sin noRollbackFor en producción).
        ArgumentCaptor<PendingRegistration> captor = ArgumentCaptor.forClass(PendingRegistration.class);
        verify(pendingRegistrationRepository).save(captor.capture());
        assertEquals(1, captor.getValue().getFailedAttempts());
        // No se crea usuario ni se firma ningún token.
        verify(userRepository, never()).saveAndFlush(any(User.class));
        verifyNoInteractions(jwtService);
    }

    /**
     * El quinto fallo borra la pendiente y responde {@code CODE_EXPIRED}.
     */
    @Test
    void verifyWithFifthWrongCodeDeletesPendingAndExpires() {
        PendingRegistration pending = pendingWithCodeAndPassword("123456", "Secreta123", 4, 5 * 60 * 1000L);
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest("ana@example.com", "000000", "Secreta123")));

        assertEquals("CODE_EXPIRED", error.getCode());
        verify(pendingRegistrationRepository).delete(pending);
        verify(pendingRegistrationRepository, never()).save(any(PendingRegistration.class));
    }

    /**
     * Un código caducado (más de 5 minutos) borra la pendiente y responde
     * {@code CODE_EXPIRED}.
     */
    @Test
    void verifyWithExpiredCodeDeletesPending() {
        PendingRegistration pending = pendingWithCodeAndPassword("123456", "Secreta123", 0, -1000L);
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest("ana@example.com", "123456", "Secreta123")));

        assertEquals("CODE_EXPIRED", error.getCode());
        verify(pendingRegistrationRepository).delete(pending);
    }

    /**
     * Verificar sin ningún registro pendiente responde {@code CODE_EXPIRED}.
     */
    @Test
    void verifyWithoutPendingRegistrationExpires() {
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest("ana@example.com", "123456", "Secreta123")));

        assertEquals("CODE_EXPIRED", error.getCode());
        verify(pendingRegistrationRepository, never()).delete(any(PendingRegistration.class));
    }

    /**
     * Verificar cuando el correo ya está en {@code users} da 409 {@code EMAIL_TAKEN} sin
     * tocar la tabla de pendientes.
     */
    @Test
    void verifyWithEmailAlreadyInUsersThrowsEmailTaken() {
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(true);

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest("ana@example.com", "123456", "Secreta123")));

        assertEquals("EMAIL_TAKEN", error.getCode());
        assertEquals(409, error.getStatus().value());
        assertEquals("Ya existe una cuenta con ese correo", error.getMessage());
        verifyNoInteractions(pendingRegistrationRepository);
    }

    /**
     * Carrera de dos {@code verify} a la vez: el {@code existsByEmail} dijo que el correo
     * estaba libre, pero al guardar choca con el UNIQUE de {@code users.email}. La excepción
     * sale del servicio tal cual (no se captura) para que la transacción se deshaga y
     * {@code GlobalExceptionHandler} responda 409; no se firma ningún token.
     */
    @Test
    void verifyRaceOnUniqueEmailPropagatesDataIntegrityViolation() {
        PendingRegistration pending = pendingWithCodeAndPassword("123456", "Secreta123", 0, 5 * 60 * 1000L);
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));
        when(userRepository.saveAndFlush(any(User.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key users.email"));

        assertThrows(DataIntegrityViolationException.class,
                () -> authService.verify(new VerifyRequest("ana@example.com", "123456", "Secreta123")));

        verifyNoInteractions(jwtService);
    }

    /**
     * Reenviar el código NO reinicia los intentos fallidos (si lo hiciera, pidiendo códigos
     * se tendrían intentos ilimitados), pero sí cambia el código, renueva los 5 minutos y
     * suma un reenvío.
     */
    @Test
    void resendDoesNotResetFailedAttempts() {
        // Pendiente con 3 intentos fallidos previos y el último correo hace 61 s.
        PendingRegistration pending = pendingWithCodeAndPassword("123456", "Secreta123", 3, 1000L);
        pending.setLastSentAt(System.currentTimeMillis() - 61 * 1000L);
        pending.setResendCount(0);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));

        MessageResponse response = authService.resend(new ResendCodeRequest("ana@example.com"));

        assertEquals("Te hemos enviado un nuevo código a tu correo", response.message());
        assertEquals(3, pending.getFailedAttempts());
        assertEquals(1, pending.getResendCount());
        // Caduca dentro de unos 5 minutos (más de 4 desde ahora).
        assertTrue(pending.getCodeExpiresAt() > System.currentTimeMillis() + 4 * 60 * 1000L);

        // El hash guardado es el del código nuevo que viaja por correo.
        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerificationCode(eq("ana@example.com"), codeCaptor.capture());
        assertTrue(passwordEncoder.matches(codeCaptor.getValue(), pending.getCodeHash()));
    }

    /**
     * Reenviar antes de 60 s da 429 {@code TOO_MANY_REQUESTS} y no envía nada.
     */
    @Test
    void resendBeforeCooldownThrowsTooManyRequests() {
        PendingRegistration pending = pendingWithCodeAndPassword("123456", "Secreta123", 0, 1000L);
        pending.setLastSentAt(System.currentTimeMillis() - 10 * 1000L); // hace 10 s
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.resend(new ResendCodeRequest("ana@example.com")));

        assertEquals("TOO_MANY_REQUESTS", error.getCode());
        assertEquals(429, error.getStatus().value());
        assertEquals("Espera 50 segundos antes de pedir otro código", error.getMessage());
        verify(pendingRegistrationRepository, never()).save(any(PendingRegistration.class));
        verifyNoInteractions(emailService);
    }

    /**
     * El cuarto reenvío (ya hubo 3) da 400 {@code CODE_EXPIRED} y borra la pendiente, aunque
     * no hayan pasado 60 s: el límite de reenvíos se mira antes que la espera.
     */
    @Test
    void resendFourthTimeDeletesPendingAndExpires() {
        PendingRegistration pending = pendingWithCodeAndPassword("123456", "Secreta123", 0, 1000L);
        pending.setLastSentAt(System.currentTimeMillis() - 10 * 1000L);
        pending.setResendCount(3); // ya se reenvió 3 veces
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.resend(new ResendCodeRequest("ana@example.com")));

        assertEquals("CODE_EXPIRED", error.getCode());
        assertEquals(400, error.getStatus().value());
        assertEquals("Has pedido demasiados códigos. Vuelve a registrarte", error.getMessage());
        verify(pendingRegistrationRepository).delete(pending);
        verifyNoInteractions(emailService);
    }

    /**
     * Las filas creadas antes de añadir {@code last_sent_at} y {@code resend_count} tienen
     * null en esas columnas: se tratan como 0 y el reenvío funciona.
     */
    @Test
    void resendWithLegacyNullColumnsTreatsThemAsZero() {
        PendingRegistration pending = pendingWithCodeAndPassword("123456", "Secreta123", 0, 1000L);
        // Ni lastSentAt ni resendCount: se quedan a null, como en la base de datos antigua.
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));

        authService.resend(new ResendCodeRequest("ana@example.com"));

        assertEquals(1, pending.getResendCount());
        assertNotNull(pending.getLastSentAt());
        verify(emailService).sendVerificationCode(eq("ana@example.com"), any(String.class));
    }

    /**
     * Reenviar sin ningún registro pendiente da 400 {@code CODE_EXPIRED}.
     */
    @Test
    void resendWithoutPendingThrowsCodeExpired() {
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class,
                () -> authService.resend(new ResendCodeRequest("ana@example.com")));

        assertEquals("CODE_EXPIRED", error.getCode());
        assertEquals("No hay ningún registro pendiente para ese correo. Regístrate primero", error.getMessage());
        verifyNoInteractions(emailService);
    }

    /**
     * Login correcto: el manager autentica, el servicio firma el JWT y devuelve el usuario.
     */
    @Test
    void loginWithCorrectCredentialsReturnsJwt() {
        User user = new User("Ana", "ana@example.com", passwordEncoder.encode("Secreta123"));
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(UsernamePasswordAuthenticationToken.authenticated(
                        new AppUserDetails(user), null, List.of()));
        when(jwtService.generateToken(user)).thenReturn("un.jwt.firmado");

        AuthResponse response = authService.login(new LoginRequest(" ANA@Example.com ", "Secreta123"));

        assertEquals("un.jwt.firmado", response.token());
        assertEquals("ana@example.com", response.user().email());
        verify(authenticationManager).authenticate(any(Authentication.class));
    }

    /**
     * Si el manager lanza {@link BadCredentialsException} (contraseña mal o correo
     * inexistente), el servicio responde 401 {@code BAD_CREDENTIALS} y no firma ningún JWT.
     */
    @Test
    void loginWithBadCredentialsThrowsBadCredentials() {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("Credenciales incorrectas"));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.login(new LoginRequest("nadie@example.com", "Secreta123")));

        assertEquals("BAD_CREDENTIALS", error.getCode());
        assertEquals(401, error.getStatus().value());
        verifyNoInteractions(jwtService);
    }

    /**
     * Crea un registro pendiente real (con hash BCrypt del código y de la contraseña) para los tests.
     *
     * @param code        código en claro que "conocerá" el usuario.
     * @param password    contraseña en claro.
     * @param failed      intentos fallidos acumulados.
     * @param ttlOffsetMs milisegundos hasta la caducidad (negativo = ya caducado).
     * @return la entidad rellenada.
     */
    private PendingRegistration pendingWithCodeAndPassword(String code, String password, int failed, long ttlOffsetMs) {
        PendingRegistration pending = new PendingRegistration("ana@example.com");
        pending.setName("Ana");
        pending.setPasswordHash(passwordEncoder.encode(password));
        pending.setCodeHash(passwordEncoder.encode(code));
        pending.setCodeExpiresAt(System.currentTimeMillis() + ttlOffsetMs);
        pending.setFailedAttempts(failed);
        pending.setCreatedAt(System.currentTimeMillis());
        return pending;
    }

}