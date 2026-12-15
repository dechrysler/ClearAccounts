package es.upm.clearaccounts.backend.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import es.upm.clearaccounts.backend.common.ApiException;

/**
 * Tests unitarios de {@link ImageStorageService} usando una carpeta temporal.
 */
class ImageStorageServiceTest {

    private static final byte[] VALID_JPEG = new byte[] {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10
    };

    private static final byte[] VALID_PNG = new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00
    };

    @TempDir
    Path tempDir;

    /** Guarda un JPEG válido en disco y devuelve la ruta relativa {@code images/<uuid>.jpg}. */
    @Test
    void storesValidJpegAndReturnsRelativeUrl() {
        ImageStorageService service = new ImageStorageService(tempDir);
        MockMultipartFile file = new MockMultipartFile("file", "ticket.jpg", "image/jpeg", VALID_JPEG);

        String url = service.store(file);

        assertThat(url).startsWith("images/").endsWith(".jpg");
        Path saved = tempDir.resolve(url.substring("images/".length()));
        assertThat(Files.exists(saved)).isTrue();
    }

    /** Guarda un PNG válido en disco y devuelve la ruta relativa {@code images/<uuid>.png}. */
    @Test
    void storesValidPngAndReturnsRelativeUrl() {
        ImageStorageService service = new ImageStorageService(tempDir);
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", VALID_PNG);

        String url = service.store(file);

        assertThat(url).startsWith("images/").endsWith(".png");
        Path saved = tempDir.resolve(url.substring("images/".length()));
        assertThat(Files.exists(saved)).isTrue();
    }

    /** Rechaza un archivo vacío con 400 {@code VALIDATION_ERROR}. */
    @Test
    void rejectsEmptyFile() {
        ImageStorageService service = new ImageStorageService(tempDir);
        MockMultipartFile empty = new MockMultipartFile("file", "vacio.jpg", "image/jpeg", new byte[0]);

        assertThatThrownBy(() -> service.store(empty))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(apiEx.getCode()).isEqualTo("VALIDATION_ERROR");
                });
    }

    /** Rechaza texto plano aunque mienta en el nombre y el Content-Type. */
    @Test
    void rejectsFakeImageWithInvalidMagicBytes() {
        ImageStorageService service = new ImageStorageService(tempDir);
        MockMultipartFile fake = new MockMultipartFile("file", "falso.jpg", "image/jpeg",
                "esto no es un jpeg".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.store(fake))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(apiEx.getCode()).isEqualTo("VALIDATION_ERROR");
                });
    }

    /** Rechaza archivos que superen los 5 MB con 413 {@code PAYLOAD_TOO_LARGE}. */
    @Test
    void rejectsFileLargerThanFiveMegabytes() {
        ImageStorageService service = new ImageStorageService(tempDir);
        byte[] oversized = new byte[(int) ImageStorageService.MAX_SIZE_BYTES + 1];
        oversized[0] = (byte) 0xFF;
        oversized[1] = (byte) 0xD8;
        oversized[2] = (byte) 0xFF;
        MockMultipartFile large = new MockMultipartFile("file", "grande.jpg", "image/jpeg", oversized);

        assertThatThrownBy(() -> service.store(large))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
                    assertThat(apiEx.getCode()).isEqualTo("PAYLOAD_TOO_LARGE");
                });
    }

}
