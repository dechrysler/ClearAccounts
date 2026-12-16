package es.upm.clearaccounts.backend.image;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * {@code POST /api/images}: sube una imagen (ticket, avatar o foto de grupo) y devuelve su
 * ruta relativa (docs/modelo-datos-y-api.md §5).
 */
@RestController
@RequestMapping("/api/images")
@Tag(name = "Imágenes")
public class ImageController {

    private final ImageStorageService imageStorageService;

    public ImageController(ImageStorageService imageStorageService) {
        this.imageStorageService = imageStorageService;
    }

    /**
     * Sube una imagen JPEG o PNG de hasta 5 MB (201).
     *
     * @param file campo multipart {@code file}.
     * @return ruta relativa de la imagen guardada.
     */
    @Operation(summary = "Subir una imagen (JPEG o PNG, máx. 5 MB)")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ImageUploadResponse upload(@RequestParam("file") MultipartFile file) {
        return new ImageUploadResponse(imageStorageService.store(file));
    }

}
