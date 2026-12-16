package es.upm.clearaccounts.backend.settlement;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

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
 * Tests web de {@link SettlementController} con la seguridad real y sin base de datos.
 */
@WebMvcTest(SettlementController.class)
@Import(SecurityConfig.class)
class SettlementControllerTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 3);
    private static final String VALID_BODY = "{\"fromUserId\":9,\"toUserId\":7,\"amountCents\":3000,"
            + "\"date\":\"2026-12-03\",\"note\":null}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SettlementService settlementService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    /** {@code POST /api/groups/{id}/settlements} sin token da 401 {@code UNAUTHORIZED}. */
    @Test
    void createWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/groups/3/settlements")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    /** Con JWT y cuerpo válido responde 201 con el JSON del contrato. */
    @Test
    void createWithValidJwtReturnsCreated() throws Exception {
        SettlementDto dto = new SettlementDto(5L, 3L, 9L, 7L, 3000L, DATE, null, 9L, 100L, 100L, false);
        when(settlementService.create(eq(9L), eq(3L), any(SettlementRequest.class))).thenReturn(dto);

        mockMvc.perform(post("/api/groups/3/settlements")
                .with(jwt().jwt(token -> token.subject("9")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.groupId").value(3))
                .andExpect(jsonPath("$.fromUserId").value(9))
                .andExpect(jsonPath("$.toUserId").value(7))
                .andExpect(jsonPath("$.amountCents").value(3000))
                .andExpect(jsonPath("$.date").value("2026-12-03"))
                .andExpect(jsonPath("$.createdBy").value(9))
                .andExpect(jsonPath("$.deleted").value(false));
    }

    /** Un importe 0 da 400 {@code VALIDATION_ERROR} sin llegar al servicio. */
    @Test
    void createWithZeroAmountReturnsValidationError() throws Exception {
        mockMvc.perform(post("/api/groups/3/settlements")
                .with(jwt().jwt(token -> token.subject("9")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fromUserId\":9,\"toUserId\":7,\"amountCents\":0,"
                        + "\"date\":\"2026-12-03\",\"note\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));

        verifyNoInteractions(settlementService);
    }

    /** {@code DELETE /api/settlements/{id}} con JWT devuelve 204 No Content. */
    @Test
    void deleteWithValidJwtReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/api/settlements/5")
                .with(jwt().jwt(token -> token.subject("9"))))
                .andExpect(status().isNoContent());

        verify(settlementService).delete(9L, 5L);
    }

}
