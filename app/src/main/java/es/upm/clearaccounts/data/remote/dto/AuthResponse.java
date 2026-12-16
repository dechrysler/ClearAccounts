package es.upm.clearaccounts.data.remote.dto;

import com.google.gson.annotations.SerializedName;

import es.upm.clearaccounts.data.model.User;

/**
 * Respuesta de login y de verificación de registro, usando el token JWT y el usuario.
 */
public final class AuthResponse {

    @SerializedName("token")
    private final String token;

    @SerializedName("user")
    private final User user;

    public AuthResponse(String token, User user) {
        this.token = token;
        this.user = user;
    }

    /** Devuelve el token JWT que se usara en la cabecera de las peticiones a la API. */
    public String getToken() {
        return token;
    }

    /** Devuelve los datos del usuario autenticado. */
    public User getUser() {
        return user;
    }
}
