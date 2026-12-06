package es.upm.clearaccounts.backend.auth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.upm.clearaccounts.backend.common.ApiException;
import es.upm.clearaccounts.backend.mail.EmailService;
import es.upm.clearaccounts.backend.security.AppUserDetails;
import es.upm.clearaccounts.backend.user.User;
import es.upm.clearaccounts.backend.user.UserDto;
import es.upm.clearaccounts.backend.user.UserRepository;

/**
 * Reglas de negocio de la autenticación: registro con código por correo, verificación,
 * reenvío, login y logout.
 *
 * <p>Es el "cerebro" del flujo de cuentas. El controlador solo recibe HTTP y llama aquí;
 * este servicio decide qué guardar, qué comprobar y qué error lanzar. Participa en:</p>
 * <ol>
 *   <li><b>register</b>: guarda los datos en {@code pending_registrations} y envía un
 *       código de 6 dígitos al correo. Aún no crea el usuario.</li>
 *   <li><b>verify</b>: comprueba el código y la contraseña; si ambos son correctos, crea el
 *       usuario en {@code users}, borra la pendiente y devuelve un <b>JWT</b> ya firmado.</li>
 *   <li><b>resend</b>: genera y envía un código nuevo para un registro pendiente, con límites
 *       de frecuencia y de número de reenvíos.</li>
 *   <li><b>login</b>: delega en Spring Security la comprobación de la contraseña y, si va
 *       bien, devuelve un JWT.</li>
 * </ol>
 *
 * <p>Conceptos clave: una contraseña nunca se guarda, se guarda su <b>hash</b> BCrypt; un
 * hash es una huella de un solo sentido (no se puede "descifrar") y BCrypt añade una "sal"
 * aleatoria para que dos contraseñas iguales produzcan hashes distintos. El <b>JWT</b> es
 * distinto de un token opaco: lleva dentro el id del usuario y la caducidad, y va firmado
 * para que no se pueda modificar (ver {@link JwtService}).</p>
 *
 * <p><b>Defensas contra abusos</b> (explicadas en detalle en cada método):</p>
 * <ul>
 *   <li><b>Secuestro previo de la cuenta</b>: {@code verify} exige también la contraseña
 *       del registro (ver {@link #verify}).</li>
 *   <li><b>Bombardeo de correos</b>: como mínimo 60 s entre dos envíos de código al mismo
 *       correo y como máximo 3 reenvíos por registro.</li>
 *   <li><b>Adivinar el código</b>: 5 intentos por registro; reenviar el código no los
 *       reinicia (si no, bastaría con pedir códigos para tener intentos infinitos).</li>
 * </ul>
 */
// @Service indica que es un componente de la capa de servicio (lo detecta Spring y lo
// inyecta en el controlador).
@Service
public class AuthService {

    /** Validez del código de verificación: 5 minutos en milisegundos. */
    private static final long CODE_TTL_MS = 5 * 60 * 1000L;

    /** Máximo de intentos fallidos con el código antes de invalidar el registro pendiente. */
    private static final int MAX_ATTEMPTS = 5;

    /** Espera mínima entre envíos de código al mismo correo: 60 segundos en milisegundos. */
    private static final long RESEND_COOLDOWN_MS = 60 * 1000L;

    /** Máximo de reenvíos permitidos por registro pendiente. */
    private static final int MAX_RESENDS = 3;

    private final UserRepository userRepository;
    private final PendingRegistrationRepository pendingRegistrationRepository;
    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;
    private final VerificationCodeGenerator verificationCodeGenerator;
    private final JwtService jwtService;
    private final EmailService emailService;

    /**
     * Inyección por constructor de todas las piezas que necesita el servicio.
     *
     * @param userRepository                     tabla {@code users}.
     * @param pendingRegistrationRepository      tabla {@code pending_registrations}.
     * @param authenticationManager              comprueba correo y contraseña en el login.
     * @param passwordEncoder                    BCrypt: hashea y comprueba contraseñas y códigos.
     * @param verificationCodeGenerator          genera los códigos aleatorios seguros.
     * @param jwtService                         firma los JWT de registro verificado y login.
     * @param emailService                       envía el código por correo.
     */
    public AuthService(UserRepository userRepository,
            PendingRegistrationRepository pendingRegistrationRepository,
            AuthenticationManager authenticationManager,
            PasswordEncoder passwordEncoder,
            VerificationCodeGenerator verificationCodeGenerator,
            JwtService jwtService,
            EmailService emailService) {
        this.userRepository = userRepository;
        this.pendingRegistrationRepository = pendingRegistrationRepository;
        this.authenticationManager = authenticationManager;
        this.passwordEncoder = passwordEncoder;
        this.verificationCodeGenerator = verificationCodeGenerator;
        this.jwtService = jwtService;
        this.emailService = emailService;
    }

    /**
     * Primer paso del registro: guarda la solicitud y envía el código por correo.
     *
     * <p>Si el correo ya pertenece a un usuario, responde 409 {@code EMAIL_TAKEN}. Si ya
     * había un registro pendiente para ese correo y han pasado al menos 60 s desde el
     * último envío, lo <b>sustituye</b> (nuevo nombre, nueva contraseña, nuevo código,
     * contador de intentos a cero, contador de reenvíos a cero): así "volver a
     * registrarse" equivale a pedir otro código. Si no han pasado 60 s, responde 429
     * {@code TOO_MANY_REQUESTS}.</p>
     *
     * @param request nombre, correo y contraseña ya validados por Bean Validation.
     * @return mensaje para la app ("Te hemos enviado un código a tu correo").
     * @throws ApiException 429 {@code TOO_MANY_REQUESTS} si no han pasado 60 s desde el
     *         último envío a ese correo.
     */
    // @Transactional envuelve todo el método en una transacción de base de datos: o se
    // guardan todos los cambios, o ninguno. Si emailService.send falla, se lanza una
    // excepción y Hibernate deshace el save de la pendiente (rollback), de modo que no queda
    // un código "fantasma" que el usuario nunca recibió.
    @Transactional
    public MessageResponse register(RegisterRequest request) {
        // El record ya normaliza el correo (minúsculas y sin espacios) al crearse.
        String email = request.email();

        // Si ya hay una cuenta con ese correo, no se puede registrar otra vez.
        if (userRepository.existsByEmail(email)) {
            throw emailTaken();
        }

        long now = System.currentTimeMillis();
        // findById(email) busca la pendiente por su clave primaria (el correo).
        PendingRegistration pending = pendingRegistrationRepository.findById(email)
                // Si no existe, se crea una nueva; si existe, se reutiliza y se sobrescribe.
                .orElseGet(() -> new PendingRegistration(email));

        // Volver a registrarse también envía un correo: se aplica la misma espera de 60 s
        // que en resend. Si no, bastaría con repetir /register para inundar el buzón ajeno.
        checkResendCooldown(pending, now);

        String code = verificationCodeGenerator.newCode();
        pending.setName(request.name());
        // Se guarda el HASH de la contraseña, nunca la contraseña. encode() genera una sal
        // aleatoria nueva y calcula el hash BCrypt (algo como "$2a$10$...").
        pending.setPasswordHash(passwordEncoder.encode(request.password()));
        // El código también se guarda hasheado: quien lea la tabla no puede usarlo.
        pending.setCodeHash(passwordEncoder.encode(code));
        pending.setCodeExpiresAt(now + CODE_TTL_MS);
        // Un registro nuevo empieza de cero: sin intentos fallidos y sin reenvíos.
        pending.setFailedAttempts(0);
        pending.setCreatedAt(now);
        pending.setLastSentAt(now);
        pending.setResendCount(0);
        pendingRegistrationRepository.save(pending);

        // El código viaja por correo. Si esto lanza una excepción, la transacción se deshace.
        emailService.sendVerificationCode(email, code);

        return new MessageResponse("Te hemos enviado un código a tu correo");
    }

    /**
     * Segundo paso del registro: comprueba el código y la contraseña, y si ambos son
     * correctos, crea la cuenta.
     *
     * <p>Casos posibles:</p>
     * <ul>
     *   <li>No hay registro pendiente (nunca se registró o ya caducó) → 400
     *       {@code CODE_EXPIRED}.</li>
     *   <li>Han pasado más de 5 minutos → se borra la pendiente y 400
     *       {@code CODE_EXPIRED}.</li>
     *   <li>El código no coincide → se suma un intento fallido y 400 {@code WRONG_CODE}
     *       indicando cuántos quedan; al 5.º fallo se borra la pendiente y 400
     *       {@code CODE_EXPIRED}.</li>
     *   <li>El código es correcto pero la contraseña no coincide con la del registro →
     *       se borra la pendiente y 400 {@code REGISTRATION_MISMATCH}
     *       «Los datos no coinciden con el registro pendiente. Vuelve a registrarte».
     *       NO cuenta como intento fallido (solo quien recibe el código llega aquí).</li>
     *   <li>El correo ya está en {@code users} (alguien lo registró mientras tanto) → 409
     *       {@code EMAIL_TAKEN}.</li>
     *   <li>Todo bien → crea {@link User}, borra la pendiente y responde 201 con
     *       {@code {token, user}}, donde {@code token} es un JWT firmado.</li>
     * </ul>
     *
     * <p><b>Por qué se pide la contraseña (secuestro previo de la cuenta).</b> Sin ella
     * existiría este ataque: (1) la víctima se registra con su correo y su contraseña;
     * (2) un atacante, que conoce ese correo, llama a {@code /register} con el mismo correo
     * y una contraseña suya, y como {@code register} sustituye la pendiente, ahora la
     * pendiente guarda la contraseña del atacante; (3) a la víctima le llega el código a
     * su correo, lo escribe en la app y la cuenta se crea... con la contraseña del
     * atacante, que ya puede entrar y ver todo lo que la víctima apunte. La defensa: el
     * código demuestra que eres dueño del correo y la contraseña demuestra que eres quien
     * hizo <i>este</i> registro. Si no coincide, se borra la pendiente para que la víctima
     * pueda registrarse de nuevo limpia.</p>
     *
     * @param request correo, código de 6 dígitos y contraseña.
     * @return JWT y datos del usuario recién creado.
     * @throws ApiException 400 {@code REGISTRATION_MISMATCH} si la contraseña no coincide.
     * @throws DataIntegrityViolationException si otra petición creó el mismo usuario a la
     *         vez; {@code GlobalExceptionHandler} la convierte en 409 {@code EMAIL_TAKEN}.
     */
    // noRollbackFor = ApiException.class: si se lanza una ApiException (código incorrecto,
    // caducado...), la transacción se CONFIRMA igualmente. Así se guardan el intento fallido
    // o el borrado de la pendiente que se hacen justo antes de lanzar el error.
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse verify(VerifyRequest request) {
        // El record ya normaliza el correo (minúsculas y sin espacios) al crearse.
        String email = request.email();

        // El correo pudo registrarse en otra petición mientras este usuario confirmaba.
        if (userRepository.existsByEmail(email)) {
            throw emailTaken();
        }

        PendingRegistration pending = pendingRegistrationRepository.findById(email)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "CODE_EXPIRED",
                        "El código ha caducado o no hay ningún registro pendiente. "
                                + "Vuelve a registrarte para recibir uno nuevo"));

        long now = System.currentTimeMillis();
        // Caducidad: el código vale 5 minutos desde que se generó.
        if (now > pending.getCodeExpiresAt()) {
            pendingRegistrationRepository.delete(pending);
            throw new ApiException(HttpStatus.BAD_REQUEST, "CODE_EXPIRED",
                    "El código ha caducado. Vuelve a registrarte o pide otro código");
        }

        // matches() compara el código en claro con el hash guardado usando BCrypt. No se
        // puede "deshacer" el hash: BCrypt vuelve a hashear el código recibido con la misma
        // sal y compara los resultados.
        if (!passwordEncoder.matches(request.code(), pending.getCodeHash())) {
            int attempts = pending.getFailedAttempts() + 1;
            if (attempts >= MAX_ATTEMPTS) {
                // Se agotaron los 5 intentos: se invalida el registro pendiente entero.
                pendingRegistrationRepository.delete(pending);
                throw new ApiException(HttpStatus.BAD_REQUEST, "CODE_EXPIRED",
                        "Has agotado los 5 intentos. Vuelve a registrarte para recibir un código nuevo");
            }
            // Se guarda el intento ANTES de lanzar la excepción; la transacción se confirma
            // gracias a noRollbackFor (si no, este save se perdería).
            pending.setFailedAttempts(attempts);
            pendingRegistrationRepository.save(pending);
            int remaining = MAX_ATTEMPTS - attempts;
            throw new ApiException(HttpStatus.BAD_REQUEST, "WRONG_CODE",
                    "Código incorrecto. Te quedan " + remaining + " intentos");
        }

        // Código correcto: ahora se comprueba la contraseña (defensa contra el secuestro
        // previo de la cuenta, ver el Javadoc). Si un atacante sustituyó la pendiente con su
        // propia contraseña, el hash no coincide con la que escribe la víctima. No cuenta
        // como intento fallido: solo llega aquí quien tiene el código de ese correo.
        if (!passwordEncoder.matches(request.password(), pending.getPasswordHash())) {
            pendingRegistrationRepository.delete(pending);
            throw new ApiException(HttpStatus.BAD_REQUEST, "REGISTRATION_MISMATCH",
                    "Los datos no coinciden con el registro pendiente. Vuelve a registrarte");
        }

        // Contraseña correcta: ahora sí se crea la cuenta real con el nombre y el hash que se
        // guardaron en el paso anterior.
        User user = new User(pending.getName(), email, pending.getPasswordHash());
        // saveAndFlush (en vez de save) manda el INSERT a PostgreSQL en este mismo momento.
        // Si dos peticiones verify del mismo correo llegan a la vez, las dos pasan el
        // existsByEmail de arriba, pero solo un INSERT puede ganar: el otro choca con el
        // UNIQUE de users.email y lanza DataIntegrityViolationException AQUÍ, dentro del
        // método. Se deja salir: la transacción se deshace y GlobalExceptionHandler la
        // convierte en 409 EMAIL_TAKEN (en vez de un 500 al terminar la transacción).
        userRepository.saveAndFlush(user);
        pendingRegistrationRepository.delete(pending);

        // La cuenta queda autenticada al registrarse: se firma un JWT con su id y su correo.
        // Con JWT no se guarda nada más en el servidor: la "sesión" es el propio token.
        String token = jwtService.generateToken(user);
        return new AuthResponse(token, UserDto.from(user));
    }

    /**
     * Reenvía el código de un registro pendiente: genera uno nuevo, reinicia la caducidad a
     * 5 minutos y envía otro correo.
     *
     * <p>Reglas (todas para que nadie pueda abusar del reenvío):</p>
     * <ul>
     *   <li>Máximo 3 reenvíos por registro pendiente; el 4.º borra la pendiente y responde
     *       400 {@code CODE_EXPIRED}. Hay que volver a registrarse.</li>
     *   <li>Mínimo 60 s desde el último envío: si no, 429 {@code TOO_MANY_REQUESTS}. Evita
     *       que alguien use nuestro servidor para llenar de correos el buzón de otro.</li>
     *   <li><b>No</b> reinicia los intentos fallidos: si lo hiciera, un atacante podría
     *       probar 4 códigos, pedir otro, probar 4 más... y adivinar con intentos
     *       ilimitados.</li>
     *   <li>El código nuevo caduca a los 5 minutos.</li>
     * </ul>
     *
     * @param request correo del registro pendiente.
     * @return mensaje para la app (202).
     * @throws ApiException 400 {@code CODE_EXPIRED} si no hay pendiente o se superan los 3
     *         reenvíos; 429 {@code TOO_MANY_REQUESTS} si no han pasado 60 s.
     */
    // Con @Transactional, si el envío del correo falla se deshace el cambio de código.
    @Transactional
    public MessageResponse resend(ResendCodeRequest request) {
        // El record ya normaliza el correo (minúsculas y sin espacios) al crearse.
        String email = request.email();

        PendingRegistration pending = pendingRegistrationRepository.findById(email)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "CODE_EXPIRED",
                        "No hay ningún registro pendiente para ese correo. Regístrate primero"));

        // El límite de reenvíos se mira ANTES que la espera: si ya no quedan reenvíos, no
        // tiene sentido decirle al usuario que espere 60 s para luego rechazarlo igual.
        // Las filas antiguas (anteriores a esta columna) tienen null: cuenta como 0.
        int resendCount = pending.getResendCount() == null ? 0 : pending.getResendCount();
        if (resendCount >= MAX_RESENDS) {
            pendingRegistrationRepository.delete(pending);
            throw new ApiException(HttpStatus.BAD_REQUEST, "CODE_EXPIRED",
                    "Has pedido demasiados códigos. Vuelve a registrarte");
        }

        long now = System.currentTimeMillis();
        checkResendCooldown(pending, now);

        String code = verificationCodeGenerator.newCode();
        pending.setCodeHash(passwordEncoder.encode(code));
        pending.setCodeExpiresAt(now + CODE_TTL_MS);
        pending.setLastSentAt(now);
        pending.setResendCount(resendCount + 1);
        // failedAttempts NO se toca a propósito (ver el Javadoc).
        pendingRegistrationRepository.save(pending);

        // Si el correo falla, la transacción se deshace y la pendiente queda como estaba.
        emailService.sendVerificationCode(email, code);

        return new MessageResponse("Te hemos enviado un nuevo código a tu correo");
    }

    /**
     * Comprueba que han pasado al menos 60 s desde el último correo enviado a esa
     * pendiente; si no, lanza 429 diciendo cuántos segundos faltan.
     *
     * <p>Se usa en {@code register} (cuando ya había una pendiente) y en {@code resend},
     * porque los dos envían un correo. Es un límite sencillo, sin librerías: basta con
     * guardar en la fila cuándo se envió el último código ({@code last_sent_at}).</p>
     *
     * @param pending registro pendiente (nuevo o existente).
     * @param now     instante actual en milisegundos.
     * @throws ApiException 429 {@code TOO_MANY_REQUESTS} si no han pasado 60 s.
     */
    private void checkResendCooldown(PendingRegistration pending, long now) {
        // null = fila nueva o anterior a esta columna: nunca se envió nada, se trata como 0.
        long lastSentAt = pending.getLastSentAt() == null ? 0 : pending.getLastSentAt();
        long elapsed = now - lastSentAt;
        if (elapsed < RESEND_COOLDOWN_MS) {
            // Se redondea hacia arriba para no decir "espera 0 segundos" cuando faltan 300 ms.
            long waitSeconds = (RESEND_COOLDOWN_MS - elapsed + 999) / 1000;
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS",
                    "Espera " + waitSeconds + " segundos antes de pedir otro código");
        }
    }

    /**
     * Inicia sesión con correo y contraseña y devuelve un JWT nuevo.
     *
     * <p>La comprobación de la contraseña <b>no</b> se hace a mano: se le pasa el correo y
     * la contraseña al {@link AuthenticationManager} de Spring Security. Él carga el
     * usuario con {@code DbUserDetailsService} y compara con BCrypt. Si el correo no existe
     * o la contraseña no coincide, lanza una {@link AuthenticationException} genérica
     * (Spring oculta el "no existe"), y nosotros respondemos el mismo 401
     * {@code BAD_CREDENTIALS} en los dos casos. Es a propósito: si dijéramos "ese correo no
     * existe", cualquiera podría averiguar qué correos están registrados probando uno a
     * uno.</p>
     *
     * @param request correo y contraseña.
     * @return JWT y datos del usuario (200).
     */
    // readOnly = true: el login solo LEE el usuario, no escribe nada (con JWT no hay fila
    // de sesión que guardar). Así se lo decimos a Spring y a Hibernate, que pueden ahorrarse
    // trabajo, y a quien lea el código.
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        // El record ya normaliza el correo (minúsculas y sin espacios) al crearse.
        String email = request.email();

        Authentication authentication;
        try {
            // unauthenticated(...) crea la petición de login SIN permisos todavía; el manager
            // la comprueba y devuelve una Authentication ya autenticada. La contraseña se
            // borra de memoria al terminar (eraseCredentials).
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(email, request.password()));
        } catch (AuthenticationException ex) {
            // BadCredentialsException para contraseña mala y también para correo inexistente:
            // Spring convierte UsernameNotFoundException en este error para no revelar datos.
            throw badCredentials();
        }

        // El manager devuelve como principal el UserDetails que creó nuestro
        // DbUserDetailsService, es decir, un AppUserDetails con la entidad User dentro.
        AppUserDetails principal = (AppUserDetails) authentication.getPrincipal();
        User user = principal.getUser();

        // Con JWT no se guarda nada en el servidor: se firma un token nuevo y listo.
        return new AuthResponse(jwtService.generateToken(user), UserDto.from(user));
    }

    /**
     * Crea la excepción 409 para un correo ya registrado.
     *
     * @return la excepción lista para lanzar.
     */
    private ApiException emailTaken() {
        return new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN",
                "Ya existe una cuenta con ese correo");
    }

    /**
     * Crea la excepción 401 de credenciales incorrectas (correo inexistente o contraseña
     * mala: mismo error en ambos casos a propósito).
     *
     * @return la excepción lista para lanzar.
     */
    private static ApiException badCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS",
                "Correo o contraseña incorrectos");
    }

}