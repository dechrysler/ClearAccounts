package es.upm.clearaccounts.data.remote.dto;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

/**
 * Cuerpo de PUT /api/me para actualizar el perfil del usuario.
 */
public final class UpdateMeRequest {

    @SerializedName("name")
    private final String name;

    @SerializedName("avatarUrl")
    @Nullable
    private final String avatarUrl;

    public UpdateMeRequest(String name, @Nullable String avatarUrl) {
        this.name = name;
        this.avatarUrl = avatarUrl;
    }

    public String getName() {
        return name;
    }

    @Nullable
    public String getAvatarUrl() {
        return avatarUrl;
    }
}
