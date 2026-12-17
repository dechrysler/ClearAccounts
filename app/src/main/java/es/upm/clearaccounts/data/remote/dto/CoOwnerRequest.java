package es.upm.clearaccounts.data.remote.dto;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

/**
 * Cuerpo de PUT /api/groups/{id}/co-owner (F29): el miembro que pasa a ser copropietario
 * o {@code null} para quitar al copropietario actual.
 *
 * El Gson de RetrofitClient omite los campos nulos, así que para quitar se envía {@code {}}
 * en vez de {@code {"userId":null}}. Es equivalente: el backend lo recibe como un record
 * Java y un campo ausente queda en {@code null}, igual que uno explícito.
 */
public final class CoOwnerRequest {

    @SerializedName("userId")
    @Nullable
    private final Long userId;

    /**
     * @param userId id del nuevo copropietario (debe ser miembro y no el creador) o null para quitarlo
     */
    public CoOwnerRequest(@Nullable Long userId) {
        this.userId = userId;
    }

    @Nullable
    public Long getUserId() {
        return userId;
    }
}
