package es.upm.clearaccounts.backend.auth;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import es.upm.clearaccounts.backend.security.SecurityConfig;
import es.upm.clearaccounts.backend.user.UserController;
import es.upm.clearaccounts.backend.user.UserDto;
import es.upm.clearaccounts.backend.user.UserRepository;
import es.upm.clearaccounts.backend.user.UserService;

/**
 * Test web de {@link AuthController} y {@link UserController} con la seguridad real de
 * Spring Security.
 *
 * <p>Arranca solo la capa web (controladores, filtros de seguridad y consejo de errores)
 * con MockMvc, sin base de datos. Comprueba lo importante del contrato: que las rutas
 * públicas se pueden llamar sin token, que una petición protegida sin token da 401 con el
 * JSON acordado y que con un JWT válido se llega al controlador.</p>
 */
// @WebMvcTest carga solo los controladores indicados y la configuración web. No arranca la
// base de datos.
@WebMvcTest({ AuthController.class, UserController.class })
// @Import añade SecurityConfig a este contexto recortado: sin él no existiría nuestra
// cadena de filtros (el test usaría la seguridad por defecto de Spring Boot).
@Import(SecurityConfig.class)
class AuthControllerTest {

    /** Cliente HTTP falso para lanzar peticiones contra los controladores. */
    @Autowired
    private MockMvc mockMvc;

    /** Servicio de autenticación falso: no se prueba su lógica aquí. */
    @MockitoBean
    private AuthService authService;

    /** Servicio de usuarios falso, que necesita UserController. */
    @MockitoBean
    private UserService userService;

    /**
     * Repositorio de usuarios falso: SecurityConfig lo necesita para crear el
     * UserDetailsService del login.
     */
    @MockitoBean
    private UserRepository userRepository;

    /**
     * Verificador de JWT falso: la cadena de filtros lo exige para arrancar. En estos tests
     * no se valida un token real; el post-procesador {@code jwt()} mete la identidad
     * directamente en el contexto de seguridad.
     */
    @MockitoBean
    private JwtDecoder jwtDecoder;

    /**
     * Un registro con un correo mal formado responde 400 {@code VALIDATION_ERROR} e indica
     * el campo que falla.
     */
    @Test
    void registerWithInvalidEmailReturnsValidationError() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Ana\",\"email\":\"no-es-un-correo\",\"password\":\"Secreta123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                // El mensaje empieza por el nombre del campo que ha fallado.
                .andExpect(jsonPath("$.message").value(containsString("email")));
    }

    /**
     * {@code POST /api/auth/login} es público: se puede llamar sin token y devuelve 200 con
     * el JWT.
     */
    @Test
    void loginWithoutTokenReturnsOk() throws Exception {
        when(authService.login(any(LoginRequest.class)))
                .thenReturn(new AuthResponse("cabecera.payload.firma",
                        new UserDto(1L, "Ana", "ana@example.com", null, 0L)));

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@example.com\",\"password\":\"Secreta123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("cabecera.payload.firma"));
    }

    /**
     * {@code GET /api/me} sin cabecera Authorization responde 401 {@code UNAUTHORIZED} con
     * el JSON del contrato (lo escribe el AuthenticationEntryPoint de los filtros).
     */
    @Test
    void meWithoutTokenReturnsUnauthorizedJson() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Debes iniciar sesión para hacer esto"));
    }

    /**
     * {@code GET /api/me} con un JWT válido (simulado con {@code jwt()}) llega al
     * controlador y devuelve 200.
     */
    @Test
    void meWithValidJwtReturnsUser() throws Exception {
        when(userService.getById(5L))
                .thenReturn(new UserDto(5L, "Ana", "ana@example.com", null, 0L));

        mockMvc.perform(get("/api/me")
                .with(jwt().jwt(token -> token.subject("5"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.email").value("ana@example.com"));
    }

    /**
     * {@code POST /api/auth/logout} está protegido: sin token da 401; con token da 204.
     */
    @Test
    void logoutRequiresTokenAndReturnsNoContent() throws Exception {
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/auth/logout")
                .with(jwt().jwt(token -> token.subject("5"))))
                .andExpect(status().isNoContent());
    }

    /**
     * Si al guardar el usuario la base de datos rechaza el correo repetido (carrera de dos
     * {@code verify} a la vez), {@code GlobalExceptionHandler} responde 409
     * {@code EMAIL_TAKEN} en vez de un 500.
     */
    @Test
    void verifyRaceOnUniqueEmailReturnsEmailTaken() throws Exception {
        when(authService.verify(any(VerifyRequest.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key users.email"));

        mockMvc.perform(post("/api/auth/register/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@example.com\",\"code\":\"123456\",\"password\":\"Secreta123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("EMAIL_TAKEN"))
                .andExpect(jsonPath("$.message").value("Ya existe una cuenta con ese correo"));
    }

    /**
     * Una contraseña de 72 "ñ" cabe en {@code @Size(max = 72)} (son 72 caracteres) pero
     * ocupa 144 bytes: se rechaza con 400 {@code VALIDATION_ERROR} antes de llegar a BCrypt
     * (que daría un 500), y el servicio no llega a llamarse.
     */
    @Test
    void registerWithPasswordOver72BytesReturnsValidationError() throws Exception {
        String password = "ñ".repeat(72);

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Ana\",\"email\":\"ana@example.com\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("passwordWithinBcryptLimit: La contraseña es demasiado "
                        + "larga: como máximo 72 bytes (la ñ y las tildes ocupan 2 bytes)"));

        verifyNoInteractions(authService);
    }

    /**
     * A nivel HTTP: {@code POST /api/auth/register} responde 202 y
     * {@code POST /api/auth/register/verify} (con correo, código y contraseña) responde 201.
     */
    @Test
    void registerReturnsAcceptedAndVerifyReturnsCreated() throws Exception {
        when(authService.register(any(RegisterRequest.class)))
                .thenReturn(new MessageResponse("Te hemos enviado un código a tu correo"));
        when(authService.verify(any(VerifyRequest.class)))
                .thenReturn(new AuthResponse("token.firmado",
                        new UserDto(1L, "Ana", "ana@example.com", null, 0L)));

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Ana\",\"email\":\"ana@example.com\",\"password\":\"Secreta123\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value("Te hemos enviado un código a tu correo"));

        mockMvc.perform(post("/api/auth/register/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@example.com\",\"code\":\"123456\",\"password\":\"Secreta123\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("token.firmado"));
    }

    /**
     * {@code POST /api/auth/login} con Content-Type text/plain responde 415
     * {@code UNSUPPORTED_MEDIA_TYPE}.
     */
    @Test
    void loginWithTextPlainReturnsUnsupportedMediaType() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.TEXT_PLAIN)
                .content("email=ana@example.com&password=Secreta123"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error").value("UNSUPPORTED_MEDIA_TYPE"))
                .andExpect(jsonPath("$.message").value("El cuerpo debe ser JSON (Content-Type: application/json)"));
    }

    /**
     * {@code GET /api/me} con Authorization: Bearer basura (JwtDecoder lanza
     * BadJwtException) responde 401 {@code UNAUTHORIZED}.
     */
    @Test
    void meWithInvalidJwtReturnsUnauthorized() throws Exception {
        // El JwtDecoder mockeado lanza BadJwtException al validar el token basura.
        when(jwtDecoder.decode("basura")).thenThrow(new BadJwtException("Invalid token"));

        mockMvc.perform(get("/api/me")
                .header("Authorization", "Bearer basura"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Debes iniciar sesión para hacer esto"));
    }

}
