package es.upm.clearaccounts.data.remote.dto;

import com.google.gson.annotations.SerializedName;

/**
 * Cuerpo de POST /api/groups/join con el código de invitación de 6 dígitos.
 */
public final class JoinGroupRequest {

    @SerializedName("code")
    private final String code;

    public JoinGroupRequest(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
