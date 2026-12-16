package es.upm.clearaccounts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import es.upm.clearaccounts.data.image.ImageLoader;
import es.upm.clearaccounts.data.local.ClearAccountsDbHelper;
import es.upm.clearaccounts.data.local.dao.CategoryDao;
import es.upm.clearaccounts.data.local.dao.ExpenseDao;
import es.upm.clearaccounts.data.local.dao.GroupDao;
import es.upm.clearaccounts.data.local.dao.SQLiteCategoryDao;
import es.upm.clearaccounts.data.local.dao.SQLiteExpenseDao;
import es.upm.clearaccounts.data.local.dao.SQLiteGroupDao;
import es.upm.clearaccounts.data.local.dao.SQLiteUserDao;
import es.upm.clearaccounts.data.local.dao.UserDao;
import es.upm.clearaccounts.data.model.Category;
import es.upm.clearaccounts.data.model.Expense;
import es.upm.clearaccounts.data.model.ExpenseSplit;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.model.GroupType;
import es.upm.clearaccounts.data.model.PaymentMethod;
import es.upm.clearaccounts.data.model.SplitType;
import es.upm.clearaccounts.data.model.User;
import es.upm.clearaccounts.data.remote.ApiErrors;
import es.upm.clearaccounts.data.remote.RetrofitClient;
import es.upm.clearaccounts.data.remote.dto.AuthResponse;
import es.upm.clearaccounts.data.remote.dto.ExpenseRequest;
import es.upm.clearaccounts.data.remote.dto.GroupRequest;
import es.upm.clearaccounts.data.remote.dto.HealthResponse;
import es.upm.clearaccounts.data.remote.dto.ImageUploadResponse;
import es.upm.clearaccounts.data.remote.dto.JoinGroupRequest;
import es.upm.clearaccounts.data.remote.dto.LoginRequest;
import es.upm.clearaccounts.data.remote.dto.MessageResponse;
import es.upm.clearaccounts.data.remote.dto.RegisterRequest;
import es.upm.clearaccounts.data.remote.dto.VerifyRequest;
import es.upm.clearaccounts.session.SessionManager;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Response;

/**
 * Test de integración end-to-end de F01 (F01.1-F01.5) contra el backend local y Mailpit.
 * Cubre los endpoints ya implementados en el backend (B01-B05); PUT /api/me, liquidaciones (B06)
 * y GET /api/sync (B07) quedan pendientes de añadir aquí cuando estén implementados en el servidor.
 * Si el servidor local no está arrancado, el test se salta limpiamente sin fallar.
 */
@RunWith(AndroidJUnit4.class)
public class F01BackendIntegrationTest {

    private static final Pattern SIX_DIGIT_CODE = Pattern.compile("\\b(\\d{6})\\b");

    private Context context;
    private UserDao userDao;
    private CategoryDao categoryDao;
    private GroupDao groupDao;
    private ExpenseDao expenseDao;
    private String mailpitBaseUrl;

    @Before
    public void setUp() {
        SessionManager.getInstance().clear();
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();

        // Comprobamos si el backend local responde; si no, saltamos el test sin romper CI.
        boolean backendUp = false;
        try {
            Response<HealthResponse> health = RetrofitClient.API.health().execute();
            backendUp = health.isSuccessful()
                    && health.body() != null
                    && "ok".equals(health.body().getStatus());
        } catch (IOException ignored) {
            backendUp = false;
        }
        Assume.assumeTrue("Backend local no disponible en " + BuildConfig.API_BASE_URL, backendUp);

        String host = URI.create(BuildConfig.API_BASE_URL).getHost();
        mailpitBaseUrl = "http://" + host + ":8025";
        Assume.assumeTrue("Mailpit no disponible en " + mailpitBaseUrl, isMailpitUp());

        ClearAccountsDbHelper dbHelper = ClearAccountsDbHelper.getInstance(context);
        dbHelper.onUpgrade(dbHelper.getWritableDatabase(), 1, 1);

        userDao = new SQLiteUserDao(dbHelper);
        categoryDao = new SQLiteCategoryDao(dbHelper);
        groupDao = new SQLiteGroupDao(dbHelper);
        expenseDao = new SQLiteExpenseDao(dbHelper);
    }

    @After
    public void tearDown() {
        SessionManager.getInstance().clear();
    }

    @Test
    public void fullF01EndToEndFlowAgainstLocalBackend() throws Exception {
        String email = "f01test_" + System.currentTimeMillis() + "@example.com";
        String password = "Password123!";

        // 1. Registro + lectura del código de 6 dígitos en Mailpit + verificación.
        Response<MessageResponse> regResp = RetrofitClient.API
                .register(new RegisterRequest("Ivan Test", email, password))
                .execute();
        assertEquals(202, regResp.code());
        assertNotNull(regResp.body());

        String code = fetchVerificationCodeFromMailpit(email);
        assertNotNull("No se encontró el código en Mailpit para " + email, code);

        Response<AuthResponse> verifyResp = RetrofitClient.API
                .verifyRegistration(new VerifyRequest(email, code, password))
                .execute();
        assertEquals(201, verifyResp.code());
        assertNotNull(verifyResp.body());
        AuthResponse auth = verifyResp.body();
        assertNotNull(auth.getToken());
        assertNotNull(auth.getUser());

        // Guardamos el token en SessionManager para que AuthInterceptor lo inyecte.
        SessionManager.getInstance().setSession(auth.getToken(), auth.getUser().getId());

        // 2. Comprobar ApiErrors con un login incorrecto (401) y GET /api/me autenticado.
        Response<AuthResponse> badLogin = RetrofitClient.API
                .login(new LoginRequest(email, "WrongPass999!"))
                .execute();
        assertEquals(401, badLogin.code());
        assertEquals("BAD_CREDENTIALS", ApiErrors.errorCode(badLogin));

        Response<User> meResp = RetrofitClient.API.getMe().execute();
        assertEquals(200, meResp.code());
        assertNotNull(meResp.body());
        User me = meResp.body();
        assertEquals(email, me.getEmail());
        userDao.upsert(me);
        assertNotNull(userDao.getById(me.getId()));

        // 3. Categorías reales -> guardar en SQLite + descargar icono real con ImageLoader.
        Response<List<Category>> catResp = RetrofitClient.API.getCategories().execute();
        assertEquals(200, catResp.code());
        assertNotNull(catResp.body());
        List<Category> categories = catResp.body();
        assertEquals(10, categories.size());
        for (Category category : categories) {
            categoryDao.upsert(category);
        }
        assertEquals(10, categoryDao.getAll().size());

        String iconPath = categories.get(0).getIconUrl();
        ImageLoader imageLoader = ImageLoader.get(context);
        File cachedIcon = imageLoader.fileFor(iconPath);
        if (cachedIcon.exists()) {
            cachedIcon.delete();
        }
        loadImageAndWait(imageLoader, iconPath, cachedIcon);
        assertTrue("El icono descargado debe quedar guardado en disco", cachedIcon.exists());

        // 4. Subida real de imagen PNG multipart -> comprobar URL devuelta y extensión en caché.
        byte[] pngBytes = createTinyPng();
        RequestBody fileBody = RequestBody.create(pngBytes, MediaType.get("image/png"));
        MultipartBody.Part part = MultipartBody.Part.createFormData("file", "ticket.png", fileBody);
        Response<ImageUploadResponse> uploadResp = RetrofitClient.API.uploadImage(part).execute();
        assertEquals(201, uploadResp.code());
        assertNotNull(uploadResp.body());
        String receiptUrl = uploadResp.body().getUrl();
        assertTrue(receiptUrl.startsWith("images/"));
        assertTrue(receiptUrl.endsWith(".png"));
        assertTrue(imageLoader.fileFor(receiptUrl).getName().endsWith(".png"));

        // 5. Grupos: crear, editar, unirse con código y guardar en SQLiteGroupDao.
        Response<Group> createGroupResp = RetrofitClient.API
                .createGroup(new GroupRequest("Viaje Test", GroupType.TRIP, null))
                .execute();
        assertEquals(201, createGroupResp.code());
        assertNotNull(createGroupResp.body());
        Group group = createGroupResp.body();
        assertEquals(6, group.getInviteCode().length());

        Response<Group> editGroupResp = RetrofitClient.API
                .updateGroup(group.getId(), new GroupRequest("Viaje Editado", GroupType.FRIENDS, null))
                .execute();
        assertEquals(200, editGroupResp.code());
        assertNotNull(editGroupResp.body());
        assertEquals("Viaje Editado", editGroupResp.body().getName());

        Response<Group> joinResp = RetrofitClient.API
                .joinGroup(new JoinGroupRequest(group.getInviteCode()))
                .execute();
        assertEquals(200, joinResp.code());
        assertNotNull(joinResp.body());
        assertEquals(group.getId(), joinResp.body().getId());

        groupDao.upsert(editGroupResp.body());
        assertNotNull(groupDao.getById(group.getId()));

        // 6. Gastos: crear personal y compartido, editar, guardar en SQLiteExpenseDao y borrar.
        long categoryId = categories.get(0).getId();
        Response<Expense> personalResp = RetrofitClient.API.createExpense(new ExpenseRequest(
                null, null, categoryId, "Café", "Prueba personal", 250L,
                "2026-12-15", PaymentMethod.CARD, receiptUrl, null, null)).execute();
        assertEquals(201, personalResp.code());
        assertNotNull(personalResp.body());
        Expense personal = personalResp.body();
        assertFalse(personal.isShared());
        expenseDao.upsert(personal);

        Response<Expense> sharedResp = RetrofitClient.API.createExpense(new ExpenseRequest(
                group.getId(), me.getId(), categoryId, "Cena", null, 4000L,
                "2026-12-15", PaymentMethod.BIZUM, null, SplitType.EQUAL,
                Collections.singletonList(new ExpenseSplit(me.getId(), 4000L, null)))).execute();
        assertEquals(201, sharedResp.code());
        assertNotNull(sharedResp.body());
        Expense shared = sharedResp.body();
        assertTrue(shared.isShared());
        assertEquals(1, shared.getSplits().size());

        Response<Expense> updatedSharedResp = RetrofitClient.API.updateExpense(shared.getId(),
                new ExpenseRequest(group.getId(), me.getId(), categoryId, "Cena Editada", null,
                        4500L, "2026-12-15", PaymentMethod.CARD, null, SplitType.EQUAL,
                        Collections.singletonList(new ExpenseSplit(me.getId(), 4500L, null)))).execute();
        assertEquals(200, updatedSharedResp.code());
        assertNotNull(updatedSharedResp.body());
        expenseDao.upsert(updatedSharedResp.body());

        assertEquals(1, expenseDao.getByGroup(group.getId()).size());
        assertEquals(2, expenseDao.getAllVisible(me.getId()).size());

        Response<Void> deleteResp = RetrofitClient.API.deleteExpense(shared.getId()).execute();
        assertEquals(204, deleteResp.code());

        Response<Void> logoutResp = RetrofitClient.API.logout().execute();
        assertEquals(204, logoutResp.code());
    }

    private void loadImageAndWait(ImageLoader loader, String path, File expectedFile) throws Exception {
        Handler mainHandler = new Handler(Looper.getMainLooper());
        ImageView[] holder = new ImageView[1];
        CountDownLatch initLatch = new CountDownLatch(1);
        mainHandler.post(() -> {
            ImageView imageView = new ImageView(context);
            holder[0] = imageView;
            loader.load(path, imageView, android.R.drawable.ic_menu_gallery);
            initLatch.countDown();
        });
        assertTrue(initLatch.await(3, TimeUnit.SECONDS));

        // Esperamos hasta 5 segundos a que la descarga termine y pinte el BitmapDrawable.
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            if (expectedFile.exists() && holder[0].getDrawable() instanceof BitmapDrawable) {
                return;
            }
            Thread.sleep(100);
        }
        assertTrue("Timeout esperando a que ImageLoader descargue " + path,
                expectedFile.exists() && holder[0].getDrawable() instanceof BitmapDrawable);
    }

    private boolean isMailpitUp() {
        try {
            String body = httpGet(mailpitBaseUrl + "/api/v1/messages");
            return body != null;
        } catch (IOException e) {
            return false;
        }
    }

    private String fetchVerificationCodeFromMailpit(String targetEmail) throws IOException {
        String listJson = httpGet(mailpitBaseUrl + "/api/v1/messages");
        JsonObject root = JsonParser.parseString(listJson).getAsJsonObject();
        JsonArray messages = root.getAsJsonArray("messages");
        for (int i = 0; i < messages.size(); i++) {
            JsonObject msg = messages.get(i).getAsJsonObject();
            JsonArray toArray = msg.getAsJsonArray("To");
            boolean matches = false;
            for (int j = 0; j < toArray.size(); j++) {
                String addr = toArray.get(j).getAsJsonObject().get("Address").getAsString();
                if (targetEmail.equalsIgnoreCase(addr)) {
                    matches = true;
                    break;
                }
            }
            if (matches) {
                String id = msg.get("ID").getAsString();
                String detailJson = httpGet(mailpitBaseUrl + "/api/v1/message/" + id);
                JsonObject detail = JsonParser.parseString(detailJson).getAsJsonObject();
                String text = detail.get("Text").getAsString();
                Matcher matcher = SIX_DIGIT_CODE.matcher(text);
                if (matcher.find()) {
                    return matcher.group(1);
                }
            }
        }
        return null;
    }

    private static String httpGet(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
        conn.setConnectTimeout(3000);
        conn.setReadTimeout(3000);
        try {
            if (conn.getResponseCode() != 200) {
                return null;
            }
            try (InputStream in = conn.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                return out.toString(StandardCharsets.UTF_8.name());
            }
        } finally {
            conn.disconnect();
        }
    }

    private static byte[] createTinyPng() {
        Bitmap bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.GREEN);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        bitmap.recycle();
        return out.toByteArray();
    }
}
