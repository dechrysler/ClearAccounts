package es.upm.clearaccounts.backend.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
// @ExtendWith(MockitoExtension.class) activa Mockito en JUnit 5 y crea los mocks de los
// campos anotados con @Mock antes de cada test.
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
    private final TokenGenerator tokenGenerator = new TokenGenerator();

    /** El servicio que se prueba, construido a mano con los mocks. */
    private AuthService authService;

    /**
     * Crea el servicio antes de cada test.
     */
    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, pendingRegistrationRepository,
                authenticationManager, passwordEncoder, tokenGenerator, jwtService, emailService);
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

        // Se captura el código que viaja por correo y se comprueba que coincide con el hash.
        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerificationCode(eq("ana@example.com"), codeCaptor.capture());
        String code = codeCaptor.getValue();
        assertEquals(6, code.length());
        assertFalse(saved.getCodeHash().contains(code));
        assertTrue(passwordEncoder.matches(code, saved.getCodeHash()));
    }

    /**
     * Verificar con el código correcto crea el usuario, borra la pendiente y devuelve el JWT
     * que firma {@link JwtService}.
     */
    @Test
    void verifyWithCorrectCodeCreatesUserAndReturnsJwt() {
        PendingRegistration pending = pendingWithCode("123456", 0, 5 * 60 * 1000L);
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));
        // save devuelve el mismo objeto que recibe (como haría JPA, que además pondría el id).
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtService.generateToken(any(User.class))).thenReturn("cabecera.payload.firma");

        AuthResponse response = authService.verify(new VerifyRequest("ana@example.com", "123456"));

        assertNotNull(response.token());
        assertEquals("cabecera.payload.firma", response.token());
        assertEquals("ana@example.com", response.user().email());
        assertEquals("Ana", response.user().name());

        // Se ha creado el usuario y se ha borrado la pendiente.
        verify(userRepository).save(any(User.class));
        verify(pendingRegistrationRepository).delete(pending);
        // Se ha firmado un JWT para ese usuario.
        verify(jwtService).generateToken(any(User.class));
    }

    /**
     * Un código incorrecto suma un intento fallido y devuelve {@code WRONG_CODE} con los
     * intentos restantes.
     */
    @Test
    void verifyWithWrongCodeIncrementsAttempts() {
        PendingRegistration pending = pendingWithCode("123456", 0, 5 * 60 * 1000L);
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest("ana@example.com", "000000")));

        assertEquals("WRONG_CODE", error.getCode());
        assertTrue(error.getMessage().contains("4"));

        // Se guarda el intento (esto es lo que se perdería sin noRollbackFor en producción).
        ArgumentCaptor<PendingRegistration> captor = ArgumentCaptor.forClass(PendingRegistration.class);
        verify(pendingRegistrationRepository).save(captor.capture());
        assertEquals(1, captor.getValue().getFailedAttempts());
        // No se crea usuario ni se firma ningún token.
        verify(userRepository, never()).save(any(User.class));
        verifyNoInteractions(jwtService);
    }

    /**
     * El quinto fallo borra la pendiente y responde {@code CODE_EXPIRED}.
     */
    @Test
    void verifyWithFifthWrongCodeDeletesPendingAndExpires() {
        PendingRegistration pending = pendingWithCode("123456", 4, 5 * 60 * 1000L);
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest("ana@example.com", "000000")));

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
        PendingRegistration pending = pendingWithCode("123456", 0, -1000L);
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));

        ApiException error = assertThrows(ApiException.class,
                () -> authService.verify(new VerifyRequest("ana@example.com", "123456")));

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
                () -> authService.verify(new VerifyRequest("ana@example.com", "123456")));

        assertEquals("CODE_EXPIRED", error.getCode());
        verify(pendingRegistrationRepository, never()).delete(any(PendingRegistration.class));
    }

    /**
     * Reenviar el código reinicia los intentos y la caducidad.
     */
    @Test
    void resendResetsAttemptsAndSendsNewCode() {
        PendingRegistration pending = pendingWithCode("123456", 3, 1000L);
        when(pendingRegistrationRepository.findById("ana@example.com")).thenReturn(Optional.of(pending));

        MessageResponse response = authService.resend(new ResendCodeRequest("ana@example.com"));

        assertEquals("Te hemos enviado un nuevo código a tu correo", response.message());
        assertEquals(0, pending.getFailedAttempts());
        assertTrue(pending.getCodeExpiresAt() > System.currentTimeMillis());

        // El código enviado es nuevo y su hash está actualizado.
        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerificationCode(eq("ana@example.com"), codeCaptor.capture());
        assertTrue(passwordEncoder.matches(codeCaptor.getValue(), pending.getCodeHash()));
    }

    /**
     * Login correcto: el manager autentica, el servicio firma el JWT y devuelve el usuario.
     */
    @Test
    void loginWithCorrectCredentialsReturnsJwt() {
        User user = new User("Ana", "ana@example.com", passwordEncoder.encode("Secreta123"));
        // El manager devuelve un Authentication autenticado con el principal que crea
        // nuestro UserDetailsService (AppUserDetails con la entidad dentro).
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(UsernamePasswordAuthenticationToken.authenticated(
                        new AppUserDetails(user), null, List.of()));
        when(jwtService.generateToken(user)).thenReturn("un.jwt.firmado");

        AuthResponse response = authService.login(new LoginRequest(" ANA@Example.com ", "Secreta123"));

        assertEquals("un.jwt.firmado", response.token());
        assertEquals("ana@example.com", response.user().email());
        // El correo que se pasa al manager ya está normalizado.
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
     * Crea un registro pendiente real (con hash BCrypt del código) para los tests.
     *
     * @param code        código en claro que "conocerá" el usuario.
     * @param failed      intentos fallidos acumulados.
     * @param ttlOffsetMs milisegundos hasta la caducidad (negativo = ya caducado).
     * @return la entidad rellenada.
     */
    private PendingRegistration pendingWithCode(String code, int failed, long ttlOffsetMs) {
        PendingRegistration pending = new PendingRegistration("ana@example.com");
        pending.setName("Ana");
        pending.setPasswordHash(passwordEncoder.encode("Secreta123"));
        pending.setCodeHash(passwordEncoder.encode(code));
        pending.setCodeExpiresAt(System.currentTimeMillis() + ttlOffsetMs);
        pending.setFailedAttempts(failed);
        pending.setCreatedAt(System.currentTimeMillis());
        return pending;
    }

}
