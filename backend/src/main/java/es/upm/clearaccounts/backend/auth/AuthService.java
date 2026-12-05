package es.upm.clearaccounts.backend.auth;

import java.util.Locale;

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
 *   <li><b>verify</b>: comprueba el código; si es correcto, crea el usuario en
 *       {@code users}, borra la pendiente y devuelve un <b>JWT</b> ya firmado.</li>
 *   <li><b>resend</b>: genera y envía un código nuevo para un registro pendiente.</li>
 *   <li><b>login</b>: delega en Spring Security la comprobación de la contraseña y, si va
 *       bien, devuelve un JWT.</li>
 * </ol>
 *
 * <p>Conceptos clave: una contraseña nunca se guarda, se guarda su <b>hash</b> BCrypt; un
 * hash es una huella de un solo sentido (no se puede "descifrar") y BCrypt añade una "sal"
 * aleatoria para que dos contraseñas iguales produzcan hashes distintos. El <b>JWT</b> es
 * distinto de un token opaco: lleva dentro el id del usuario y la caducidad, y va firmado
 * para que no se pueda modificar (ver {@link JwtService}).</p>
 */
// @Service indica que es un componente de la capa de servicio (lo detecta Spring y lo
// inyecta en el controlador).
@Service
public class AuthService {

    /** Validez del código de verificación: 5 minutos en milisegundos. */
    private static final long CODE_TTL_MS = 5 * 60 * 1000L;

    /** Máximo de intentos fallidos con el código antes de invalidar el registro pendiente. */
    private static final int MAX_ATTEMPTS = 5;

    private final UserRepository userRepository;
    private final PendingRegistrationRepository pendingRegistrationRepository;
    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;
    private final TokenGenerator tokenGenerator;
    private final JwtService jwtService;
    private final EmailService emailService;

    /**
     * Inyección por constructor de todas las piezas que necesita el servicio.
     *
     * @param userRepository                 tabla {@code users}.
     * @param pendingRegistrationRepository  tabla {@code pending_registrations}.
     * @param authenticationManager          comprueba correo y contraseña en el login.
     * @param passwordEncoder                BCrypt: hashea y comprueba contraseñas y códigos.
     * @param tokenGenerator                 genera los códigos aleatorios seguros.
     * @param jwtService                     firma los JWT de registro verificado y login.
     * @param emailService                   envía el código por correo.
     */
    public AuthService(UserRepository userRepository,
            PendingRegistrationRepository pendingRegistrationRepository,
            AuthenticationManager authenticationManager,
            PasswordEncoder passwordEncoder,
            TokenGenerator tokenGenerator,
            JwtService jwtService,
            EmailService emailService) {
        this.userRepository = userRepository;
        this.pendingRegistrationRepository = pendingRegistrationRepository;
        this.authenticationManager = authenticationManager;
        this.passwordEncoder = passwordEncoder;
        this.tokenGenerator = tokenGenerator;
        this.jwtService = jwtService;
        this.emailService = emailService;
    }

    /**
     * Primer paso del registro: guarda la solicitud y envía el código por correo.
     *
     * <p>Si el correo ya pertenece a un usuario, responde 409 {@code EMAIL_TAKEN}. Si ya
     * había un registro pendiente para ese correo, lo <b>sustituye</b> (nuevo nombre, nueva
     * contraseña, nuevo código y contador de intentos a cero): así "volver a registrarse"
     * equivale a pedir otro código.</p>
     *
     * @param request nombre, correo y contraseña ya validados por Bean Validation.
     * @return mensaje para la app ("Te hemos enviado un código a tu correo").
     */
    // @Transactional envuelve todo el método en una transacción de base de datos: o se
    // guardan todos los cambios, o ninguno. Si emailService.send falla, se lanza una
    // excepción y Hibernate deshace el save de la pendiente (rollback), de modo que no queda
    // un código "fantasma" que el usuario nunca recibió.
    @Transactional
    public MessageResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());

        // Si ya hay una cuenta con ese correo, no se puede registrar otra vez.
        if (userRepository.existsByEmail(email)) {
            throw emailTaken();
        }

        long now = System.currentTimeMillis();
        // findById(email) busca la pendiente por su clave primaria (el correo).
        PendingRegistration pending = pendingRegistrationRepository.findById(email)
                // Si no existe, se crea una nueva; si existe, se reutiliza y se sobrescribe.
                .orElseGet(() -> new PendingRegistration(email));

        String code = tokenGenerator.newCode();
        pending.setName(request.name());
        // Se guarda el HASH de la contraseña, nunca la contraseña. encode() genera una sal
        // aleatoria nueva y calcula el hash BCrypt (algo como "$2a$10$...").
        pending.setPasswordHash(passwordEncoder.encode(request.password()));
        // El código también se guarda hasheado: quien lea la tabla no puede usarlo.
        pending.setCodeHash(passwordEncoder.encode(code));
        pending.setCodeExpiresAt(now + CODE_TTL_MS);
        pending.setFailedAttempts(0);
        pending.setCreatedAt(now);
        pendingRegistrationRepository.save(pending);

        // El código viaja por correo. Si esto lanza una excepción, la transacción se deshace.
        emailService.sendVerificationCode(email, code);

        return new MessageResponse("Te hemos enviado un código a tu correo");
    }

    /**
     * Segundo paso del registro: comprueba el código y, si es correcto, crea la cuenta.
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
     *   <li>El correo ya está en {@code users} (alguien lo registró mientras tanto) → 409
     *       {@code EMAIL_TAKEN}.</li>
     *   <li>Todo bien → crea {@link User}, borra la pendiente y responde 201 con
     *       {@code {token, user}}, donde {@code token} es un JWT firmado.</li>
     * </ul>
     *
     * @param request correo y código de 6 dígitos.
     * @return JWT y datos del usuario recién creado.
     */
    // noRollbackFor = ApiException.class es CLAVE y tiene truco: por defecto, lanzar una
    // excepción RuntimeException hace rollback y se perdería el "intento fallido" que
    // acabamos de guardar. Con noRollbackFor, cuando la excepción es una ApiException
    // (los errores previstos) la transacción SÍ se confirma, así que el contador de
    // intentos y el borrado de la pendiente quedan guardados. Para cualquier otra
    // excepción (por ejemplo, un fallo de la base de datos) sí hay rollback.
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse verify(VerifyRequest request) {
        String email = normalizeEmail(request.email());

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

        // Código correcto: ahora sí se crea la cuenta real con el nombre y el hash que se
        // guardaron en el paso anterior.
        User user = new User(pending.getName(), email, pending.getPasswordHash());
        userRepository.save(user);
        pendingRegistrationRepository.delete(pending);

        // La cuenta queda autenticada al registrarse: se firma un JWT con su id y su correo.
        // Ya no hay tabla de sesiones: el token se valida solo con la firma y la caducidad.
        String token = jwtService.generateToken(user);
        return new AuthResponse(token, UserDto.from(user));
    }

    /**
     * Reenvía el código de un registro pendiente: genera uno nuevo, reinicia la caducidad a
     * 5 minutos, pone los intentos a cero y envía otro correo.
     *
     * @param request correo del registro pendiente.
     * @return mensaje para la app (202).
     */
    @Transactional
    public MessageResponse resend(ResendCodeRequest request) {
        String email = normalizeEmail(request.email());

        PendingRegistration pending = pendingRegistrationRepository.findById(email)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "CODE_EXPIRED",
                        "No hay ningún registro pendiente para ese correo. Regístrate primero"));

        String code = tokenGenerator.newCode();
        pending.setCodeHash(passwordEncoder.encode(code));
        pending.setCodeExpiresAt(System.currentTimeMillis() + CODE_TTL_MS);
        pending.setFailedAttempts(0);
        pendingRegistrationRepository.save(pending);

        // Si el correo falla, la transacción se deshace y la pendiente queda como estaba.
        emailService.sendVerificationCode(email, code);

        return new MessageResponse("Te hemos enviado un nuevo código a tu correo");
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
    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());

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
     * Normaliza un correo: quita espacios y pasa a minúsculas.
     *
     * <p>Así " Ana@Example.com " y "ana@example.com" se consideran el mismo correo al buscar
     * y al guardar; PostgreSQL distingue mayúsculas, y sin esto se podrían crear dos cuentas
     * con el mismo correo escrito de forma distinta.</p>
     *
     * @param email correo tal y como llega.
     * @return el correo normalizado.
     */
    private String normalizeEmail(String email) {
        // Locale.ROOT hace la conversión igual en cualquier máquina, sin depender del idioma.
        return email.trim().toLowerCase(Locale.ROOT);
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
