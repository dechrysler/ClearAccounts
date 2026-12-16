package es.upm.clearaccounts.backend.user;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import es.upm.clearaccounts.backend.security.SecurityConfig;

/**
 * Tests web de {@link UserController} con la seguridad real y sin base de datos.
 */
@WebMvcTest(UserController.class)
@Import(SecurityConfig.class)
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    /** {@code PUT /api/me} sin token da 401 {@code UNAUTHORIZED}. */
    @Test
    void updateWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(put("/api/me")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Ana\",\"avatarUrl\":null}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    /** {@code PUT /api/me} con JWT y cuerpo válido devuelve 200 con el usuario actualizado. */
    @Test
    void updateWithValidJwtReturnsOk() throws Exception {
        UserDto dto = new UserDto(7L, "Ana María", "ana@example.com", "images/nuevo.jpg", 200L);
        when(userService.updateMe(eq(7L), any(UpdateMeRequest.class))).thenReturn(dto);

        mockMvc.perform(put("/api/me")
                .with(jwt().jwt(token -> token.subject("7")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Ana María\",\"avatarUrl\":\"images/nuevo.jpg\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.name").value("Ana María"))
                .andExpect(jsonPath("$.avatarUrl").value("images/nuevo.jpg"))
                .andExpect(jsonPath("$.updatedAt").value(200));
    }

    /** Un nombre de 1 carácter da 400 {@code VALIDATION_ERROR} sin llegar al servicio. */
    @Test
    void updateWithTooShortNameReturnsValidationError() throws Exception {
        mockMvc.perform(put("/api/me")
                .with(jwt().jwt(token -> token.subject("7")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"A\",\"avatarUrl\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));

        verifyNoInteractions(userService);
    }

}
