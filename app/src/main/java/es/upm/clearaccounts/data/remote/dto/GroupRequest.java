package es.upm.clearaccounts.data.remote.dto;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

import es.upm.clearaccounts.data.model.GroupType;

/**
 * Cuerpo de POST /api/groups y PUT /api/groups/{id}.
 */
public final class GroupRequest {

    @SerializedName("name")
    private final String name;

    @SerializedName("type")
    private final GroupType type;

    @SerializedName("imageUrl")
    @Nullable
    private final String imageUrl;

    public GroupRequest(String name, GroupType type, @Nullable String imageUrl) {
        this.name = name;
        this.type = type;
        this.imageUrl = imageUrl;
    }

    public String getName() {
        return name;
    }

    public GroupType getType() {
        return type;
    }

    @Nullable
    public String getImageUrl() {
        return imageUrl;
    }
}
