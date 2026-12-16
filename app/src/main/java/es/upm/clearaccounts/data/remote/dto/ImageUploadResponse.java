package es.upm.clearaccounts.data.remote.dto;

import com.google.gson.annotations.SerializedName;

/**
 * Respuesta de POST /api/images, ruta relativa de la imagen que se ha subido.
 */
public final class ImageUploadResponse {

    @SerializedName("url")
    private final String url;

    public ImageUploadResponse(String url) {
        this.url = url;
    }

    /** Devuelve la ruta relativa de la imagen. (images/...) */
    public String getUrl() {
        return url;
    }
}
