package es.upm.clearaccounts.backend.image;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import es.upm.clearaccounts.backend.category.CategoryController;
import es.upm.clearaccounts.backend.category.CategoryDto;
import es.upm.clearaccounts.backend.category.CategoryService;
import es.upm.clearaccounts.backend.security.SecurityConfig;

/**
 * Tests web de {@link CategoryController}, {@link ImageController} y el acceso público a
 * {@code /images/**} con la seguridad real.
 */
@WebMvcTest({ CategoryController.class, ImageController.class })
@Import({ SecurityConfig.class, ImageWebConfig.class })
class CategoryAndImageControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CategoryService categoryService;

    @MockitoBean
    private ImageStorageService imageStorageService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    /** {@code GET /api/categories} exige JWT: sin token da 401. */
    @Test
    void categoriesWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/categories"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    /** {@code GET /api/categories} con JWT devuelve la lista del contrato. */
    @Test
    void categoriesWithValidJwtReturnsList() throws Exception {
        when(categoryService.findAll()).thenReturn(List.of(
                new CategoryDto(1L, "Alimentación", "images/categories/food.png", "#2A9D8F", 1),
                new CategoryDto(2L, "Restaurantes", "images/categories/restaurants.png", "#E07A5F", 2)
        ));

        mockMvc.perform(get("/api/categories").with(jwt().jwt(token -> token.subject("5"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Alimentación"))
                .andExpect(jsonPath("$[1].iconUrl").value("images/categories/restaurants.png"));
    }

    /** {@code POST /api/images} exige JWT: sin token da 401. */
    @Test
    void uploadImageWithoutTokenReturnsUnauthorized() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "ticket.jpg", "image/jpeg",
                new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF });

        mockMvc.perform(multipart("/api/images").file(file))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHORIZED"));
    }

    /** {@code POST /api/images} con JWT y archivo válido responde 201 con la ruta relativa. */
    @Test
    void uploadImageWithValidJwtReturnsCreated() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "ticket.jpg", "image/jpeg",
                new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF });
        when(imageStorageService.store(any())).thenReturn("images/abc123.jpg");

        mockMvc.perform(multipart("/api/images").file(file).with(jwt().jwt(token -> token.subject("5"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.url").value("images/abc123.jpg"));
    }

    /** {@code POST /api/images} sin el campo {@code file} da 400 {@code VALIDATION_ERROR}. */
    @Test
    void uploadImageWithoutFilePartReturnsValidationError() throws Exception {
        mockMvc.perform(multipart("/api/images").with(jwt().jwt(token -> token.subject("5"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
    }

    /** Los iconos de categoría en {@code GET /images/categories/**} son públicos y responden 200 PNG. */
    @Test
    void categoryIconIsPublicAndReturnsPng() throws Exception {
        mockMvc.perform(get("/images/categories/restaurants.png"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));
    }

    /** Una imagen inexistente en {@code GET /images/**} da 404 (no 401), confirmando que la ruta es pública. */
    @Test
    void missingImageWithoutTokenReturnsNotFound() throws Exception {
        mockMvc.perform(get("/images/no-existe.jpg"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

}
