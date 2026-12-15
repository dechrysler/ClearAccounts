package es.upm.clearaccounts.backend.expense;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
 * Tests web de {@link ExpenseController} con la seguridad real y sin base de datos.
 */
@WebMvcTest(ExpenseController.class)
@Import(SecurityConfig.class)
class ExpenseControllerTest {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExpenseService expenseService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    /** {@code POST /api/expenses} sin token da 401 {@code UNAUTHORIZED}. */
    @Test
    void createWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/expenses")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validPersonalJson(TODAY)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    /** {@code POST /api/expenses} con JWT y JSON válido responde 201 con el gasto creado. */
    @Test
    void createWithValidJwtReturnsCreated() throws Exception {
        ExpenseDto dto = new ExpenseDto(41L, null, 5L, 5L, 2L, "Cena", null, 1250L,
                TODAY, PaymentMethod.CARD, null, null, null, 100L, 100L, false);
        when(expenseService.create(eq(5L), any(ExpenseRequest.class))).thenReturn(dto);

        mockMvc.perform(post("/api/expenses")
                .with(jwt().jwt(token -> token.subject("5")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(validPersonalJson(TODAY)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(41))
                .andExpect(jsonPath("$.amountCents").value(1250))
                .andExpect(jsonPath("$.splits").doesNotExist());
    }

    /** Un importe <= 0 da 400 {@code VALIDATION_ERROR} sin llegar al servicio. */
    @Test
    void createWithZeroAmountReturnsValidationError() throws Exception {
        String body = "{\"categoryId\":2,\"concept\":\"Cena\",\"amountCents\":0,"
                + "\"date\":\"" + TODAY + "\",\"paymentMethod\":\"CARD\"}";

        mockMvc.perform(post("/api/expenses")
                .with(jwt().jwt(token -> token.subject("5")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));

        verifyNoInteractions(expenseService);
    }

    /** Una fecha futura da 400 {@code VALIDATION_ERROR} sin llegar al servicio. */
    @Test
    void createWithFutureDateReturnsValidationError() throws Exception {
        LocalDate tomorrow = TODAY.plusDays(1);

        mockMvc.perform(post("/api/expenses")
                .with(jwt().jwt(token -> token.subject("5")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(validPersonalJson(tomorrow)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));

        verifyNoInteractions(expenseService);
    }

    /** {@code PUT /api/expenses/{id}} con JWT devuelve 200 con el gasto editado. */
    @Test
    void updateWithValidJwtReturnsOk() throws Exception {
        ExpenseDto dto = new ExpenseDto(41L, null, 5L, 5L, 2L, "Cena editada", null, 1500L,
                TODAY, PaymentMethod.BIZUM, null, null, null, 100L, 200L, false);
        when(expenseService.update(eq(5L), eq(41L), any(ExpenseRequest.class))).thenReturn(dto);

        mockMvc.perform(put("/api/expenses/41")
                .with(jwt().jwt(token -> token.subject("5")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(validPersonalJson(TODAY)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.concept").value("Cena editada"));
    }

    /** {@code DELETE /api/expenses/{id}} con JWT devuelve 204 No Content. */
    @Test
    void deleteWithValidJwtReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/api/expenses/41")
                .with(jwt().jwt(token -> token.subject("5"))))
                .andExpect(status().isNoContent());

        verify(expenseService).delete(5L, 41L);
    }

    private static String validPersonalJson(LocalDate date) {
        return "{\"groupId\":null,\"payerId\":null,\"categoryId\":2,\"concept\":\"Cena\","
                + "\"description\":null,\"amountCents\":1250,\"date\":\"" + date + "\","
                + "\"paymentMethod\":\"CARD\",\"receiptUrl\":null,\"splitType\":null,\"splits\":null}";
    }

}
