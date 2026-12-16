package es.upm.clearaccounts.backend.image;

/**
 * Respuesta de {@code POST /api/images} (docs/modelo-datos-y-api.md §5).
 *
 * @param url ruta relativa de la imagen subida (p. ej. {@code images/9be2d0.jpg}).
 */
public record ImageUploadResponse(String url) {

}
