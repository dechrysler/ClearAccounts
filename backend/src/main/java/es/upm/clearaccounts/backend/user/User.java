package es.upm.clearaccounts.backend.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Una cuenta registrada: tabla {@code users} (docs/modelo-datos-y-api.md §2).
 *
 * <p>Se crea en {@code AuthService.verify} cuando el usuario acierta el código del correo.
 * Nunca sale en la API: se convierte a {@link UserDto} para no exponer el hash de la
 * contraseña.</p>
 */
@Entity
// "user" es palabra reservada en PostgreSQL: por eso la tabla se llama users.
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String name;

    // El UNIQUE de la base de datos impide dos cuentas con el mismo correo aunque dos
    // peticiones lleguen a la vez (ver AuthService.verify).
    @Column(nullable = false, unique = true, length = 120)
    private String email;

    /** Hash BCrypt de la contraseña; nunca la contraseña en claro. */
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    /** Ruta relativa del avatar (p. ej. {@code images/3fa1c2.jpg}) o null. */
    @Column(name = "avatar_url", length = 300)
    private String avatarUrl;

    /** Milisegundos desde 1970 con el reloj del servidor, como todas las fechas de la API. */
    @Column(name = "created_at")
    private long createdAt;

    @Column(name = "updated_at")
    private long updatedAt;

    /** Constructor vacío que exige JPA para leer filas; el resto del código usa el otro. */
    protected User() {
    }

    /**
     * Crea un usuario nuevo con la fecha actual y sin avatar.
     *
     * @param name         nombre ya validado.
     * @param email        correo normalizado.
     * @param passwordHash hash BCrypt de la contraseña.
     */
    public User(String name, String email, String passwordHash) {
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        long now = System.currentTimeMillis();
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * Actualiza los campos editables del perfil y refresca {@code updatedAt} con el reloj
     * del servidor para que la sincronización lo detecte.
     *
     * @param name      nombre ya validado y recortado.
     * @param avatarUrl ruta relativa del avatar o {@code null}.
     */
    public void updateProfile(String name, String avatarUrl) {
        this.name = name;
        this.avatarUrl = avatarUrl;
        this.updatedAt = System.currentTimeMillis();
    }

    /** @return id generado por la base de datos (null hasta guardarlo). */
    public Long getId() {
        return id;
    }

    /** @return nombre visible. */
    public String getName() {
        return name;
    }

    /** @return correo en minúsculas. */
    public String getEmail() {
        return email;
    }

    /** @return hash BCrypt de la contraseña (solo para comprobarla en el login). */
    public String getPasswordHash() {
        return passwordHash;
    }

    /** @return ruta relativa del avatar o null. */
    public String getAvatarUrl() {
        return avatarUrl;
    }

    /** @return milisegundos de la última modificación. */
    public long getUpdatedAt() {
        return updatedAt;
    }

}
