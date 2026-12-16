package es.upm.clearaccounts.data.model;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

/**
 * Datos de un usuario de ClearAccounts.
 * Nunca incluira informacion sensible
 */
public final class User {

    @SerializedName("id")
    private final long id;

    @SerializedName("name")
    private final String name;

    @SerializedName("email")
    private final String email;

    @SerializedName("avatarUrl")
    @Nullable
    private final String avatarUrl;

    @SerializedName("updatedAt")
    private final long updatedAt;

    /**
     * Crea una instancia de usuario.
     *
     * @param id identificador del usuario en el servidor
     * @param name nombre visible
     * @param email correo electrónico en minúsculas
     * @param avatarUrl ruta relativa de la foto de perfil o null si no tiene
     * @param updatedAt última modificación en milisegundos UTC
     */
    public User(long id, String name, String email, @Nullable String avatarUrl, long updatedAt) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.avatarUrl = avatarUrl;
        this.updatedAt = updatedAt;
    }

    /** Devuelve el identificador del usuario en el servidor. */
    public long getId() {
        return id;
    }

    /** Devuelve el nombre visible del usuario. */
    public String getName() {
        return name;
    }

    /** Devuelve el correo electrónico del usuario. */
    public String getEmail() {
        return email;
    }

    /** Devuelve la ruta relativa del avatar o null si no tiene. */
    @Nullable
    public String getAvatarUrl() {
        return avatarUrl;
    }

    /** Devuelve la fecha de última modificación en milisegundos UTC. */
    public long getUpdatedAt() {
        return updatedAt;
    }
}
