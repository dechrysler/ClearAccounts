package es.upm.clearaccounts.backend.image;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import es.upm.clearaccounts.backend.common.ApiException;

/**
 * Valida y guarda en disco las imágenes subidas por los usuarios ({@code POST /api/images}).
 *
 * <p>Comprueba los magic bytes (cabecera binaria) en lugar de fiarse del {@code Content-Type}
 * o del nombre original del archivo, y genera un nombre aleatorio (UUID) para evitar
 * colisiones y rutas maliciosas.</p>
 */
@Service
public class ImageStorageService {

    /** Tamaño máximo permitido por el contrato: 5 MB. */
    static final long MAX_SIZE_BYTES = 5L * 1024 * 1024;

    private final Path uploadDir;

    /**
     * Crea el servicio apuntando a la carpeta de subidas configurada.
     *
     * @param uploadDir ruta de la carpeta de imágenes ({@code app.upload-dir}).
     */
    public ImageStorageService(@Value("${app.upload-dir:./uploads}") Path uploadDir) {
        this.uploadDir = uploadDir.toAbsolutePath().normalize();
    }

    /**
     * Valida que el archivo sea un JPEG o PNG de hasta 5 MB, lo guarda con nombre UUID y
     * devuelve su ruta relativa ({@code images/<uuid>.jpg} o {@code .png}).
     *
     * @param file archivo recibido en la petición multipart.
     * @return ruta relativa lista para guardar en gastos, grupos o perfiles.
     */
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "file: el archivo de imagen es obligatorio");
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "PAYLOAD_TOO_LARGE",
                    "La imagen supera el tamaño máximo permitido (5 MB)");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                    "No se pudo leer la imagen subida");
        }

        if (bytes.length > MAX_SIZE_BYTES) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "PAYLOAD_TOO_LARGE",
                    "La imagen supera el tamaño máximo permitido (5 MB)");
        }

        String extension = detectExtension(bytes);
        if (extension == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "file: solo se admiten imágenes JPEG o PNG");
        }

        String filename = UUID.randomUUID() + extension;
        try {
            Files.createDirectories(uploadDir);
            Files.write(uploadDir.resolve(filename), bytes);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                    "No se pudo guardar la imagen");
        }
        return "images/" + filename;
    }

    private static String detectExtension(byte[] bytes) {
        if (isJpeg(bytes)) {
            return ".jpg";
        }
        if (isPng(bytes)) {
            return ".png";
        }
        return null;
    }

    private static boolean isJpeg(byte[] bytes) {
        return bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] bytes) {
        return bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A;
    }

}
