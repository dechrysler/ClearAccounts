package es.upm.clearaccounts.data.remote.dto;

import com.google.gson.annotations.SerializedName;

/**
 * Cuerpo de POST /api/auth/register/resend para pedir un nuevo código por correo.
 */
public final class ResendCodeRequest {

    @SerializedName("email")
    private final String email;

    public ResendCodeRequest(String email) {
        this.email = email;
    }

    public String getEmail() {
        return email;
    }
}
