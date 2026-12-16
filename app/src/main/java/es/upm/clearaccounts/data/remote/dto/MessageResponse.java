package es.upm.clearaccounts.data.remote.dto;

import com.google.gson.annotations.SerializedName;

/**
 * Respuesta generica de la API, con un mensaje.
 */
public final class MessageResponse {

    @SerializedName("message")
    private final String message;

    public MessageResponse(String message) {
        this.message = message;
    }

    /** Devuelve el mensaje enviado por el servidor. */
    public String getMessage() {
        return message;
    }
}
