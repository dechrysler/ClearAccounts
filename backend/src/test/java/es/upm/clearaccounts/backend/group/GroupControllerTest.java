package es.upm.clearaccounts.backend.group;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
 * Tests web de {@link GroupController} con la seguridad real y sin base de datos.
 */
@WebMvcTest(GroupController.class)
@Import(SecurityConfig.class)
class GroupControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GroupService groupService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    /** {@code POST /api/groups} sin token da 401 {@code UNAUTHORIZED}. */
    @Test
    void createWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/groups")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Viaje\",\"type\":\"TRIP\",\"imageUrl\":null}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    /** {@code POST /api/groups} con JWT y JSON válido responde 201 con el código de 6 dígitos. */
    @Test
    void createWithValidJwtReturnsCreated() throws Exception {
        GroupDto dto = new GroupDto(3L, "Viaje", GroupType.TRIP, null, "482913", 5L, null, 100L, 100L, false);
        when(groupService.create(eq(5L), any(GroupRequest.class))).thenReturn(dto);

        mockMvc.perform(post("/api/groups")
                .with(jwt().jwt(token -> token.subject("5")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Viaje\",\"type\":\"TRIP\",\"imageUrl\":null}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.inviteCode").value("482913"));
    }

    /** Un nombre de 1 carácter da 400 {@code VALIDATION_ERROR} sin llamar al servicio. */
    @Test
    void createWithTooShortNameReturnsValidationError() throws Exception {
        mockMvc.perform(post("/api/groups")
                .with(jwt().jwt(token -> token.subject("5")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"A\",\"type\":\"TRIP\",\"imageUrl\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));

        verifyNoInteractions(groupService);
    }

    /** {@code PUT /api/groups/{id}} con JWT devuelve 200 con el grupo editado. */
    @Test
    void updateWithValidJwtReturnsOk() throws Exception {
        GroupDto dto = new GroupDto(3L, "Viaje 2026", GroupType.TRIP, null, "482913", 5L, null, 100L, 200L, false);
        when(groupService.update(eq(5L), eq(3L), any(GroupRequest.class))).thenReturn(dto);

        mockMvc.perform(put("/api/groups/3")
                .with(jwt().jwt(token -> token.subject("5")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Viaje 2026\",\"type\":\"TRIP\",\"imageUrl\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Viaje 2026"));
    }

    /** {@code PUT /api/groups/{id}/co-owner} con JWT devuelve 200 con {@code coOwnerId} en el grupo. */
    @Test
    void setCoOwnerWithValidJwtReturnsOk() throws Exception {
        GroupDto dto = new GroupDto(3L, "Viaje", GroupType.TRIP, null, "482913", 5L, 9L, 100L, 200L, false);
        when(groupService.setCoOwner(eq(5L), eq(3L), eq(new CoOwnerRequest(9L)))).thenReturn(dto);

        mockMvc.perform(put("/api/groups/3/co-owner")
                .with(jwt().jwt(token -> token.subject("5")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":9}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coOwnerId").value(9));
    }

    /** {@code PUT /api/groups/{id}/co-owner} con {@code userId} null quita al copropietario. */
    @Test
    void setCoOwnerWithNullUserIdRemovesCoOwner() throws Exception {
        GroupDto dto = new GroupDto(3L, "Viaje", GroupType.TRIP, null, "482913", 5L, null, 100L, 300L, false);
        when(groupService.setCoOwner(eq(5L), eq(3L), eq(new CoOwnerRequest(null)))).thenReturn(dto);

        mockMvc.perform(put("/api/groups/3/co-owner")
                .with(jwt().jwt(token -> token.subject("5")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coOwnerId").isEmpty());
    }

    /** {@code PUT /api/groups/{id}/co-owner} sin token da 401 {@code UNAUTHORIZED}. */
    @Test
    void setCoOwnerWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(put("/api/groups/3/co-owner")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":9}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    /** {@code POST /api/groups/join} con formato de código inválido da 400 {@code VALIDATION_ERROR}. */
    @Test
    void joinWithInvalidCodeFormatReturnsValidationError() throws Exception {
        mockMvc.perform(post("/api/groups/join")
                .with(jwt().jwt(token -> token.subject("5")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));

        verifyNoInteractions(groupService);
    }

    /** {@code POST /api/groups/join} con código de 6 dígitos devuelve 200 con el grupo. */
    @Test
    void joinWithValidCodeReturnsOk() throws Exception {
        GroupDto dto = new GroupDto(3L, "Viaje", GroupType.TRIP, null, "482913", 7L, null, 100L, 100L, false);
        when(groupService.join(eq(5L), any(JoinGroupRequest.class))).thenReturn(dto);

        mockMvc.perform(post("/api/groups/join")
                .with(jwt().jwt(token -> token.subject("5")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"482913\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3));
    }

}
