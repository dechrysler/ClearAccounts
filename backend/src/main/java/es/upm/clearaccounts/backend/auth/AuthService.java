package es.upm.clearaccounts.backend.auth;

import java.security.SecureRandom;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import es.upm.clearaccounts.backend.common.ApiException;
import es.upm.clearaccounts.backend.mail.EmailService;
import es.upm.clearaccounts.backend.user.User;
import es.upm.clearaccounts.backend.user.UserDto;
import es.upm.clearaccounts.backend.user.UserRepository;

/**
 * Reglas de las cuentas: registro con código por correo ({@link #register},
 * {@link #verify}, {@link #resend}) y login ({@link #login}).
 *
 * <p>Límites contra abusos: el código vale {@value #CODE_MINUTES} minutos y admite
 * {@value #MAX_ATTEMPTS} intentos fallidos; entre dos correos al mismo destinatario hay que
 * esperar {@value #RESEND_WAIT_SECONDS} s; y se puede reenviar como mucho
 * {@value #MAX_RESENDS} veces.</p>
 *
 * <p>Una fila de {@code pending_registrations} solo se borra al crear la cuenta o con
 * {@code REGISTRATION_MISMATCH}. Si se agotan los intentos o los reenvíos, o caduca el
 * código, la fila sigue existiendo para recordar cuándo se envió el último correo: así un
 * {@code /register} inmediato no puede saltarse la espera.</p>
 */
@Service
public class AuthService {

    static final int CODE_MINUTES = 5;
    static final int MAX_ATTEMPTS = 5;
    static final int RESEND_WAIT_SECONDS = 60;
    static final int MAX_RESENDS = 3;

    /** Generador aleatorio criptográfico: los códigos no se pueden predecir. */
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final PendingRegistrationRepository pendingRegistrationRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailService emailService;

    /** Hash de una contraseña que nadie usa; ver {@link #login}. */
    private final String dummyHash;

    public AuthService(UserRepository userRepository,
            PendingRegistrationRepository pendingRegistrationRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            EmailService emailService) {
        this.userRepository = userRepository;
        this.pendingRegistrationRepository = pendingRegistrationRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.emailService = emailService;
        this.dummyHash = passwordEncoder.encode("hash-ficticio-para-igualar-tiempos");
    }

    /**
     * Paso 1 del registro: guarda los datos en {@code pending_registrations} y envía un
     * código al correo. La cuenta todavía no existe.
     *
     * <p>Si el correo ya tiene cuenta → 409 {@code EMAIL_TAKEN}. Si ya había una fila
     * pendiente, se sobrescribe y empieza de cero (intentos y reenvíos a 0), pero solo si
     * han pasado {@value #RESEND_WAIT_SECONDS} s desde el último correo; si no → 429.</p>
     *
     * @param request datos del formulario, ya validados.
     * @return mensaje para la app (202).
     */
    @Transactional
    public MessageResponse register(RegisterRequest request) {
        String email = request.email();
        if (userRepository.existsByEmail(email)) {
            throw emailTaken();
        }

        long now = System.currentTimeMillis();
        PendingRegistration pending = pendingRegistrationRepository.findById(email)
                .orElseGet(() -> new PendingRegistration(email));
        checkWait(pending, now);

        pending.setName(request.name());
        pending.setPasswordHash(passwordEncoder.encode(request.password()));
        pending.setFailedAttempts(0);
        pending.setResendCount(0);
        sendNewCode(pending, now);
        return new MessageResponse("Te hemos enviado un código a tu correo");
    }

    /**
     * Paso 2 del registro: si el código y la contraseña son correctos, crea la cuenta,
     * borra la fila pendiente y devuelve un JWT (201).
     *
     * <ul>
     *   <li>Sin fila, intentos agotados o código caducado → 400 {@code CODE_EXPIRED} (la
     *       fila no se borra).</li>
     *   <li>Código incorrecto → se guarda el intento y 400 {@code WRONG_CODE}; al llegar a
     *       {@value #MAX_ATTEMPTS} la fila queda agotada y la respuesta es
     *       {@code CODE_EXPIRED}.</li>
     *   <li>Código bien pero contraseña distinta → se borra la fila y 400
     *       {@code REGISTRATION_MISMATCH}. No cuenta como intento.</li>
     *   <li>Correo ya registrado (antes o a la vez que esta petición) → 409
     *       {@code EMAIL_TAKEN}.</li>
     * </ul>
     *
     * <p><b>Por qué se pide la contraseña (secuestro previo de la cuenta).</b> Sin ella:
     * (1) Ana se registra; (2) un atacante que conoce su correo se registra con ese correo y
     * su propia contraseña, y como {@link #register} sobrescribe la fila, ahora guarda la
     * contraseña del atacante; (3) a Ana le llega el código, lo escribe y la cuenta se crea
     * con la contraseña del atacante, que ya puede entrar y ver lo que Ana apunte. El código
     * demuestra que eres dueño del correo; la contraseña, que eres quien hizo <i>este</i>
     * registro. Si no coincide, se borra la fila para que Ana pueda registrarse de nuevo al
     * momento. Borrarla no abre un atajo para mandar más correos: para llegar aquí hace falta
     * el código, que solo tiene quien lee ese buzón.</p>
     *
     * @param request correo, código y contraseña.
     * @return JWT y datos del usuario creado.
     */
    // noRollbackFor: los errores previstos confirman lo guardado antes de lanzarlos (el
    // intento fallido o el borrado de la fila).
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse verify(VerifyRequest request) {
        String email = request.email();
        if (userRepository.existsByEmail(email)) {
            throw emailTaken();
        }

        PendingRegistration pending = pendingRegistrationRepository.findById(email)
                .orElseThrow(() -> codeExpired("El código ha caducado o no hay ningún registro pendiente. "
                        + "Vuelve a registrarte para recibir uno nuevo"));
        if (pending.getFailedAttempts() >= MAX_ATTEMPTS) {
            throw attemptsExhausted();
        }
        if (System.currentTimeMillis() > pending.getCodeExpiresAt()) {
            throw codeExpired("El código ha caducado. Vuelve a registrarte o pide otro código");
        }

        if (!passwordEncoder.matches(request.code(), pending.getCodeHash())) {
            int attempts = pending.getFailedAttempts() + 1;
            pending.setFailedAttempts(attempts);
            pendingRegistrationRepository.save(pending);
            if (attempts >= MAX_ATTEMPTS) {
                throw attemptsExhausted();
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "WRONG_CODE",
                    "Código incorrecto. Te quedan " + (MAX_ATTEMPTS - attempts) + " intentos");
        }

        if (!passwordEncoder.matches(request.password(), pending.getPasswordHash())) {
            pendingRegistrationRepository.delete(pending);
            throw new ApiException(HttpStatus.BAD_REQUEST, "REGISTRATION_MISMATCH",
                    "Los datos no coinciden con el registro pendiente. Vuelve a registrarte");
        }

        User user = new User(pending.getName(), email, pending.getPasswordHash());
        try {
            // saveAndFlush hace el INSERT ya: si otra petición creó la misma cuenta a la vez,
            // el UNIQUE de users.email falla aquí y no al terminar el método.
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            // Tras un INSERT fallido la transacción no se puede confirmar: se marca para
            // deshacer, porque noRollbackFor intentaría confirmarla y daría un 500.
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            throw emailTaken();
        }
        pendingRegistrationRepository.delete(pending);
        return new AuthResponse(jwtService.generateToken(user), UserDto.from(user));
    }

    /**
     * Envía un código nuevo a un registro pendiente (202) y renueva su caducidad.
     *
     * <ul>
     *   <li>Sin fila o con los intentos agotados → 400 {@code CODE_EXPIRED}.</li>
     *   <li>Ya hubo {@value #MAX_RESENDS} reenvíos → 400 {@code CODE_EXPIRED}. Se mira antes
     *       que la espera, para no hacer esperar a quien igualmente se va a rechazar.</li>
     *   <li>No han pasado {@value #RESEND_WAIT_SECONDS} s desde el último correo → 429.</li>
     *   <li>No reinicia los intentos fallidos: si lo hiciera, pidiendo códigos se tendrían
     *       intentos ilimitados para adivinarlo.</li>
     * </ul>
     *
     * @param request correo del registro pendiente.
     * @return mensaje para la app (202).
     */
    @Transactional
    public MessageResponse resend(ResendCodeRequest request) {
        PendingRegistration pending = pendingRegistrationRepository.findById(request.email())
                .orElseThrow(() -> codeExpired("No hay ningún registro pendiente para ese correo. Regístrate primero"));
        if (pending.getFailedAttempts() >= MAX_ATTEMPTS) {
            throw attemptsExhausted();
        }
        if (pending.getResendCount() >= MAX_RESENDS) {
            throw codeExpired("Has pedido demasiados códigos. Vuelve a registrarte");
        }

        long now = System.currentTimeMillis();
        checkWait(pending, now);
        pending.setResendCount(pending.getResendCount() + 1);
        sendNewCode(pending, now);
        return new MessageResponse("Te hemos enviado un nuevo código a tu correo");
    }

    /**
     * Comprueba correo y contraseña y devuelve un JWT nuevo (200).
     *
     * <p>Correo inexistente y contraseña mala dan el mismo 401 {@code BAD_CREDENTIALS}, y si
     * el correo no existe se compara igualmente con un hash ficticio para que el tiempo de
     * respuesta no delate qué correos tienen cuenta. (Quien quiera saberlo puede verlo en el
     * 409 de {@code /register}: es una decisión de usabilidad del contrato.)</p>
     *
     * @param request correo y contraseña.
     * @return JWT y datos del usuario.
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        Optional<User> user = userRepository.findByEmail(request.email());
        String hash = user.map(User::getPasswordHash).orElse(dummyHash);
        boolean passwordMatches = passwordEncoder.matches(request.password(), hash);
        if (user.isEmpty() || !passwordMatches) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Correo o contraseña incorrectos");
        }
        return new AuthResponse(jwtService.generateToken(user.get()), UserDto.from(user.get()));
    }

    /** 429 si no han pasado {@value #RESEND_WAIT_SECONDS} s desde el último correo a esa fila. */
    private void checkWait(PendingRegistration pending, long now) {
        long waitMs = RESEND_WAIT_SECONDS * 1000L - (now - pending.getLastSentAt());
        if (waitMs > 0) {
            // Redondeo hacia arriba: no decir «espera 0 segundos» si faltan 300 ms.
            long waitSeconds = (waitMs + 999) / 1000;
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS",
                    "Espera " + waitSeconds + " segundos antes de pedir otro código");
        }
    }

    /**
     * Genera un código, guarda su hash, su caducidad y la hora del envío, y lo manda por
     * correo. Si el correo falla, la transacción de quien llama se deshace.
     */
    private void sendNewCode(PendingRegistration pending, long now) {
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        pending.setCodeHash(passwordEncoder.encode(code));
        pending.setCodeExpiresAt(now + CODE_MINUTES * 60_000L);
        pending.setLastSentAt(now);
        pendingRegistrationRepository.save(pending);
        emailService.sendVerificationCode(pending.getEmail(), code, CODE_MINUTES);
    }

    private static ApiException emailTaken() {
        return new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Ya existe una cuenta con ese correo");
    }

    private static ApiException attemptsExhausted() {
        return codeExpired("Has agotado los " + MAX_ATTEMPTS
                + " intentos. Vuelve a registrarte para recibir un código nuevo");
    }

    private static ApiException codeExpired(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "CODE_EXPIRED", message);
    }

}
