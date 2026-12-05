package es.upm.clearaccounts.backend.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Entidad JPA de la tabla {@code users}: una cuenta registrada en ClearAccounts.
 *
 * <p>Existe una fila por usuario. Las columnas están descritas en
 * docs/modelo-datos-y-api.md §2. La contraseña **nunca** se guarda en claro: en
 * {@code passwordHash} va el resultado de BCrypt, que no se puede deshacer.</p>
 *
 * <p>En el flujo de registro/login: la fila se crea en el paso {@code register/verify}
 * (cuando el usuario acierta el código del correo) y se consulta en el login y en
 * {@code GET /api/me}.</p>
 *
 * <p>Esta clase nunca sale de la API: se convierte a {@link UserDto} antes de responder,
 * para no exponer jamás el hash de la contraseña.</p>
 */
// @Entity le dice a Hibernate (el ORM que usa Spring Data JPA) que esta clase representa
// una tabla: cada objeto User será una fila y cada campo una columna.
@Entity
// @Table fija el nombre exacto de la tabla. Sin esto, Hibernate usaría "user", que en
// PostgreSQL es una palabra reservada y daría error.
@Table(name = "users")
public class User {

    /** Id interno autogenerado por la base de datos (bigserial en PostgreSQL). */
    // @Id marca la clave primaria de la tabla.
    @Id
    // @GeneratedValue(IDENTITY) significa "el id lo genera la base de datos" (columna
    // serial/bigserial). Hibernate inserta sin id y luego lee el que asignó PostgreSQL.
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Nombre visible del usuario (2–40 caracteres). */
    // @Column permite ajustar la columna: obligatoria (nullable=false) y longitud máxima.
    @Column(nullable = false, length = 40)
    private String name;

    /** Correo electrónico; único y siempre guardado en minúsculas. */
    // unique = true crea una restricción UNIQUE en PostgreSQL: la base de datos impide
    // dos usuarios con el mismo correo, incluso si el código de Java fallara.
    @Column(nullable = false, unique = true, length = 120)
    private String email;

    /** Hash BCrypt de la contraseña. Nunca se devuelve en la API. */
    // El nombre Java (passwordHash) se traduce a snake_case (password_hash) en PostgreSQL
    // por la estrategia de nombres por defecto de Spring Boot.
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    /** Ruta relativa del avatar (p. ej. {@code images/3fa1c2.jpg}) o {@code null}. */
    @Column(name = "avatar_url", length = 300)
    private String avatarUrl;

    /** Momento de creación en milisegundos desde 1970, con el reloj del servidor. */
    @Column(name = "created_at")
    private long createdAt;

    /** Última modificación en milisegundos; lo usa la sincronización de la app. */
    @Column(name = "updated_at")
    private long updatedAt;

    /**
     * Constructor vacío exigido por JPA.
     *
     * <p>Hibernate necesita poder crear el objeto sin argumentos para rellenarlo después
     * al leer una fila. Se deja {@code protected} para que el resto del código use el
     * constructor útil y no cree usuarios a medias.</p>
     */
    protected User() {
    }

    /**
     * Crea un usuario nuevo con lo mínimo necesario para el registro.
     *
     * <p>Las fechas se ponen al momento actual y el avatar empieza a {@code null}.</p>
     *
     * @param name         nombre visible, ya validado y sin espacios sobrantes.
     * @param email        correo normalizado (minúsculas, sin espacios).
     * @param passwordHash hash BCrypt de la contraseña (nunca la contraseña en claro).
     */
    public User(String name, String email, String passwordHash) {
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        // System.currentTimeMillis() es el reloj del servidor en milisegundos: el formato
        // de fechas que usa toda la API (docs/modelo-datos-y-api.md §1).
        long now = System.currentTimeMillis();
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** @return id interno del usuario. */
    public Long getId() {
        return id;
    }

    /** @return nombre visible. */
    public String getName() {
        return name;
    }

    /** @param name nuevo nombre visible. */
    public void setName(String name) {
        this.name = name;
    }

    /** @return correo en minúsculas. */
    public String getEmail() {
        return email;
    }

    /** @param email nuevo correo (ya normalizado). */
    public void setEmail(String email) {
        this.email = email;
    }

    /** @return hash BCrypt de la contraseña. */
    public String getPasswordHash() {
        return passwordHash;
    }

    /** @param passwordHash nuevo hash BCrypt. */
    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /** @return ruta relativa del avatar o {@code null}. */
    public String getAvatarUrl() {
        return avatarUrl;
    }

    /** @param avatarUrl ruta relativa del avatar o {@code null}. */
    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }

    /** @return milisegundos de creación. */
    public long getCreatedAt() {
        return createdAt;
    }

    /** @param createdAt milisegundos de creación. */
    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    /** @return milisegundos de la última modificación. */
    public long getUpdatedAt() {
        return updatedAt;
    }

    /** @param updatedAt milisegundos de la última modificación. */
    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }

}
