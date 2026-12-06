package es.upm.clearaccounts.backend.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Registro "a medias": alguien ha pedido crear una cuenta, pero todavía no ha
 * introducido el código que le llegó por correo.
 *
 * <p>Existe para que la tabla {@code users} no se llene de cuentas sin confirmar. Hasta
 * que el código es correcto, los datos (nombre, hash de la contraseña y código) viven
 * aquí; al confirmar se crea el {@code User}, se firma un JWT y se borra esta fila.
 * También permite reenviar el código y contar los intentos fallidos.</p>
 *
 * <p>La clave primaria es el propio correo: solo puede haber un registro pendiente por
 * correo, y registrar de nuevo ese correo lo sustituye.</p>
 *
 * <p>Corresponde a la tabla {@code pending_registrations} de
 * docs/modelo-datos-y-api.md §2. Es interna del servidor: nunca se devuelve en la API.</p>
 */
@Entity
@Table(name = "pending_registrations")
public class PendingRegistration {

    /** Correo pendiente de confirmar; es la clave primaria. */
    // @Id en un String: la PK es el texto del correo (varchar(120)), no un número.
    @Id
    @Column(length = 120)
    private String email;

    /** Nombre que tendrá el usuario cuando confirme. */
    @Column(length = 40)
    private String name;

    /** Hash BCrypt de la contraseña elegida (nunca en claro). */
    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    /** Hash BCrypt del código de 6 dígitos (nunca el código en claro). */
    @Column(name = "code_hash", length = 100)
    private String codeHash;

    /** Momento (ms) en que el código deja de valer: 5 minutos después de generarse. */
    @Column(name = "code_expires_at")
    private long codeExpiresAt;

    /** Veces que se ha probado un código incorrecto (máximo 5). */
    @Column(name = "failed_attempts")
    private int failedAttempts;

    /** Momento (ms) en que se pidió el registro. */
    @Column(name = "created_at")
    private long createdAt;

    /**
     * Momento (ms) del último correo con código, para exigir 60 s entre dos envíos.
     *
     * <p>Es {@code Long} (admite null) y no {@code long} a propósito: con
     * {@code ddl-auto=update}, Hibernate añade la columna a una tabla que ya tiene filas y
     * no puede ponerla NOT NULL sin valor por defecto. Esas filas antiguas quedan con null,
     * que {@code AuthService} trata como 0 (nunca se envió nada).</p>
     */
    @Column(name = "last_sent_at")
    private Long lastSentAt;

    /**
     * Cuántas veces se ha reenviado el código (máximo 3 por registro pendiente). Admite
     * null por la misma razón que {@link #lastSentAt}; null cuenta como 0.
     */
    @Column(name = "resend_count")
    private Integer resendCount;

    /**
     * Constructor vacío que exige JPA.
     *
     * <p>Hibernate lo usa para reconstruir la entidad al leer de la base de datos.</p>
     */
    protected PendingRegistration() {
    }

    /**
     * Crea un registro pendiente para un correo.
     *
     * <p>El resto de campos se rellenan desde el servicio con los setters.</p>
     *
     * @param email correo normalizado (minúsculas, sin espacios).
     */
    public PendingRegistration(String email) {
        this.email = email;
    }

    /** @return el correo pendiente de confirmar. */
    public String getEmail() {
        return email;
    }

    /** @return nombre elegido. */
    public String getName() {
        return name;
    }

    /** @param name nombre elegido. */
    public void setName(String name) {
        this.name = name;
    }

    /** @return hash BCrypt de la contraseña. */
    public String getPasswordHash() {
        return passwordHash;
    }

    /** @param passwordHash hash BCrypt de la contraseña. */
    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /** @return hash BCrypt del código. */
    public String getCodeHash() {
        return codeHash;
    }

    /** @param codeHash hash BCrypt del código. */
    public void setCodeHash(String codeHash) {
        this.codeHash = codeHash;
    }

    /** @return milisegundos en que caduca el código. */
    public long getCodeExpiresAt() {
        return codeExpiresAt;
    }

    /** @param codeExpiresAt milisegundos en que caduca el código. */
    public void setCodeExpiresAt(long codeExpiresAt) {
        this.codeExpiresAt = codeExpiresAt;
    }

    /** @return intentos fallidos acumulados. */
    public int getFailedAttempts() {
        return failedAttempts;
    }

    /** @param failedAttempts intentos fallidos acumulados. */
    public void setFailedAttempts(int failedAttempts) {
        this.failedAttempts = failedAttempts;
    }

    /** @return milisegundos de creación del registro pendiente. */
    public long getCreatedAt() {
        return createdAt;
    }

    /** @param createdAt milisegundos de creación del registro pendiente. */
    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    /** @return milisegundos del último envío de código (null = nunca). */
    public Long getLastSentAt() {
        return lastSentAt;
    }

    /** @param lastSentAt milisegundos del último envío de código. */
    public void setLastSentAt(Long lastSentAt) {
        this.lastSentAt = lastSentAt;
    }

    /** @return contador de reenvíos (null = 0). */
    public Integer getResendCount() {
        return resendCount;
    }

    /** @param resendCount contador de reenvíos. */
    public void setResendCount(Integer resendCount) {
        this.resendCount = resendCount;
    }

}
