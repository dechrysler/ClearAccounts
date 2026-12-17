package es.upm.clearaccounts.data.remote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;

import org.junit.Test;

import java.util.Collections;

import es.upm.clearaccounts.data.model.ExpenseSplit;
import es.upm.clearaccounts.data.model.PaymentMethod;
import es.upm.clearaccounts.data.model.SplitType;
import es.upm.clearaccounts.data.remote.dto.AuthResponse;
import es.upm.clearaccounts.data.remote.dto.CoOwnerRequest;
import es.upm.clearaccounts.data.remote.dto.ExpenseRequest;
import es.upm.clearaccounts.data.remote.dto.ImageUploadResponse;
import es.upm.clearaccounts.data.remote.dto.SyncResponse;
import okhttp3.MediaType;
import okhttp3.ResponseBody;
import retrofit2.Response;

/**
 * Comprueba los DTOs de red con Gson, ApiErrors y que RetrofitClient.API crea
 * llamadas válidas sin errores de anotaciones.
 */
public class ApiDtoJsonTest {

    private final Gson gson = new Gson();

    @Test
    public void deserializesAuthAndImageResponses() {
        String authJson = "{\"token\":\"jwt-demo\","
                + "\"user\":{\"id\":7,\"name\":\"Ana\",\"email\":\"ana@example.com\","
                + "\"avatarUrl\":null,\"updatedAt\":1765000000000}}";
        AuthResponse auth = gson.fromJson(authJson, AuthResponse.class);

        assertEquals("jwt-demo", auth.getToken());
        assertNotNull(auth.getUser());
        assertEquals(7L, auth.getUser().getId());

        ImageUploadResponse upload = gson.fromJson(
                "{\"url\":\"images/9be2d0.jpg\"}", ImageUploadResponse.class);
        assertEquals("images/9be2d0.jpg", upload.getUrl());
    }

    @Test
    public void syncResponseHandlesNullListsSafely() {
        String json = "{\"serverTime\":1765000123456}";
        SyncResponse sync = gson.fromJson(json, SyncResponse.class);

        assertEquals(1765000123456L, sync.getServerTime());
        assertTrue(sync.getUsers().isEmpty());
        assertTrue(sync.getCategories().isEmpty());
        assertTrue(sync.getGroups().isEmpty());
        assertTrue(sync.getMembers().isEmpty());
        assertTrue(sync.getExpenses().isEmpty());
        assertTrue(sync.getSettlements().isEmpty());
    }

    @Test
    public void serializesExpenseRequest() {
        ExpenseRequest request = new ExpenseRequest(
                3L, 7L, 2L, "Cena", null, 3000L, "2026-12-01",
                PaymentMethod.CARD, null, SplitType.EQUAL,
                Collections.singletonList(new ExpenseSplit(7L, 3000L, null)));

        String json = gson.toJson(request);

        assertTrue(json.contains("\"groupId\":3"));
        assertTrue(json.contains("\"amountCents\":3000"));
        assertTrue(json.contains("\"paymentMethod\":\"CARD\""));
        assertTrue(json.contains("\"splitType\":\"EQUAL\""));
    }

    @Test
    public void serializesCoOwnerRequest() {
        assertEquals("{\"userId\":9}", gson.toJson(new CoOwnerRequest(9L)));
        // Quitar al copropietario: Gson omite el nulo y el backend (record Java) lo lee como
        // userId = null igualmente, así que {} equivale a {"userId":null}.
        assertEquals("{}", gson.toJson(new CoOwnerRequest(null)));
    }

    @Test
    public void apiErrorsReadsErrorJson() {
        ResponseBody errorBody = ResponseBody.create(
                "{\"error\":\"SPLIT_MISMATCH\",\"message\":\"Las partes no suman el importe\"}",
                MediaType.get("application/json"));
        Response<Void> failed = Response.error(400, errorBody);

        ApiErrors.ErrorBody parsed = ApiErrors.parse(failed);

        assertNotNull(parsed);
        assertEquals("SPLIT_MISMATCH", parsed.error);
        assertEquals("Las partes no suman el importe", parsed.message);
    }

    @Test
    public void apiErrorsReturnsNullOnInvalidJson() {
        ResponseBody errorBody = ResponseBody.create(
                "<html>502 Bad Gateway</html>",
                MediaType.get("text/html"));
        Response<Void> failed = Response.error(502, errorBody);

        assertNull(ApiErrors.message(failed));
    }

    @Test
    public void retrofitClientBuildsEndpointsWithoutAnnotationErrors() {
        // Comprueba que Retrofit valida las anotaciones de los endpoints al crear los Call.
        assertNotNull(RetrofitClient.API.health());
        assertNotNull(RetrofitClient.API.sync(0L));
        assertNotNull(RetrofitClient.API.deleteExpense(1L));
        assertNotNull(RetrofitClient.API.deleteSettlement(1L));
        assertNotNull(RetrofitClient.API.setCoOwner(1L, new CoOwnerRequest(null)));
    }
}
