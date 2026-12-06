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

import es.upm.clearaccounts.backend.common.HealthController;
import es.upm.clearaccounts.backend.security.SecurityConfig;
import es.upm.clearaccounts.backend.user.UserController;
import es.upm.clearaccounts.backend.user.UserDto;
import es.upm.clearaccounts.backend.user.UserService;

/**
 * Tests de la capa web (todos los controladores) con la seguridad real y sin base de
 * datos: rutas públicas y protegidas, códigos HTTP y el JSON de error del contrato.
 */
@WebMvcTest({ AuthController.class, UserController.class, HealthController.class })
// Sin este @Import se usaría la seguridad por defecto de Spring Boot, no la nuestra.
@Import(SecurityConfig.class)
class AuthControllerTest {

    private static final String VERIFY_JSON =
            "{\"email\":\"ana@example.com\",\"code\":\"123456\",\"password\":\"Secreta123\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private UserService userService;

    /** La cadena de filtros lo exige; los tests meten la identidad con {@code jwt()}. */
    @MockitoBean
    private JwtDecoder jwtDecoder;

    /** {@code /api/health} es pública. */
    @Test
    void healthWithoutTokenReturnsOk() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
    }

    /**
     * {@code /v3/api-docs} no lo bloquea la seguridad: en este recorte springdoc no se carga,
     * así que llega al final y da 404 (no 401). Swagger completo se prueba con el servidor.
     */
    @Test
    void apiDocsWithoutTokenIsNotBlockedBySecurity() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    /** Un correo mal formado da 400 {@code VALIDATION_ERROR} con el nombre del campo. */
    @Test
    void registerWithInvalidEmailReturnsValidationError() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Ana\",\"email\":\"no-es-un-correo\",\"password\":\"Secreta123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(containsString("email")));
    }

    /** 72 «ñ» caben en {@code @Size(max = 72)} pero son 144 bytes: 400 sin llamar al servicio. */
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

    /** {@code /register} responde 202 y {@code /register/verify} 201, sin token. */
    @Test
    void registerReturnsAcceptedAndVerifyReturnsCreated() throws Exception {
        when(authService.register(any(RegisterRequest.class)))
                .thenReturn(new MessageResponse("Te hemos enviado un código a tu correo"));
        when(authService.verify(any(VerifyRequest.class)))
                .thenReturn(new AuthResponse("token.firmado", new UserDto(1L, "Ana", "ana@example.com", null, 0L)));

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Ana\",\"email\":\"ana@example.com\",\"password\":\"Secreta123\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value("Te hemos enviado un código a tu correo"));

        mockMvc.perform(post("/api/auth/register/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VERIFY_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("token.firmado"));
    }

    /**
     * Una restricción de la base de datos que ningún servicio traduce acaba en el 409
     * genérico {@code CONFLICT}, no en un 500.
     */
    @Test
    void dataIntegrityViolationReturnsGenericConflict() throws Exception {
        when(authService.verify(any(VerifyRequest.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        mockMvc.perform(post("/api/auth/register/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VERIFY_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value("El dato ya existe o entra en conflicto con otro"));
    }

    /** {@code /login} es público y devuelve 200 con el JWT. */
    @Test
    void loginWithoutTokenReturnsOk() throws Exception {
        when(authService.login(any(LoginRequest.class)))
                .thenReturn(new AuthResponse("cabecera.payload.firma", new UserDto(1L, "Ana", "ana@example.com", null, 0L)));

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ana@example.com\",\"password\":\"Secreta123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("cabecera.payload.firma"));
    }

    /** Un cuerpo que no es JSON da 415, no 500. */
    @Test
    void loginWithTextPlainReturnsUnsupportedMediaType() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.TEXT_PLAIN)
                .content("email=ana@example.com&password=Secreta123"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    /** {@code /api/me} sin token: 401 con el JSON del contrato (escrito por los filtros). */
    @Test
    void meWithoutTokenReturnsUnauthorizedJson() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Debes iniciar sesión para hacer esto"));
    }

    /** {@code /api/me} con un token que el verificador rechaza: el mismo 401. */
    @Test
    void meWithInvalidJwtReturnsUnauthorized() throws Exception {
        when(jwtDecoder.decode("basura")).thenThrow(new BadJwtException("Invalid token"));

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer basura"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    /** {@code /api/me} con un JWT válido llega al controlador con el id del claim {@code sub}. */
    @Test
    void meWithValidJwtReturnsUser() throws Exception {
        when(userService.getById(5L)).thenReturn(new UserDto(5L, "Ana", "ana@example.com", null, 0L));

        mockMvc.perform(get("/api/me").with(jwt().jwt(token -> token.subject("5"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.email").value("ana@example.com"));
    }

    /** {@code /logout} está protegido: sin token 401, con token 204. */
    @Test
    void logoutRequiresTokenAndReturnsNoContent() throws Exception {
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/logout").with(jwt().jwt(token -> token.subject("5"))))
                .andExpect(status().isNoContent());
    }

}
