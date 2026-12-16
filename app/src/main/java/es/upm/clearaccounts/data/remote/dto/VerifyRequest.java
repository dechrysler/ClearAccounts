package es.upm.clearaccounts.data.remote.dto;

import com.google.gson.annotations.SerializedName;

/**
 * Cuerpo de POST /api/auth/register/verify con el código de 6 dígitos
 * y la misma contraseña introducida en el formulario de registro.
 */
public final class VerifyRequest {

    @SerializedName("email")
    private final String email;

    @SerializedName("code")
    private final String code;

    @SerializedName("password")
    private final String password;

    public VerifyRequest(String email, String code, String password) {
        this.email = email;
        this.code = code;
        this.password = password;
    }

    public String getEmail() {
        return email;
    }

    public String getCode() {
        return code;
    }

    public String getPassword() {
        return password;
    }
}
