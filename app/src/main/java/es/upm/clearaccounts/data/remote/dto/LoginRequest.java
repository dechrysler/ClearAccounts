package es.upm.clearaccounts.data.remote.dto;

import com.google.gson.annotations.SerializedName;

/**
 * Cuerpo de POST /api/auth/login con correo y contraseña.
 */
public final class LoginRequest {

    @SerializedName("email")
    private final String email;

    @SerializedName("password")
    private final String password;

    public LoginRequest(String email, String password) {
        this.email = email;
        this.password = password;
    }

    public String getEmail() {
        return email;
    }

    public String getPassword() {
        return password;
    }
}
