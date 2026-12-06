package es.upm.clearaccounts.backend.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Registro a medias: alguien pidió una cuenta y aún no ha escrito el código del correo
 * (tabla {@code pending_registrations}, solo del servidor).
 *
 * <p>Existe para que {@code users} no se llene de cuentas sin confirmar. La clave es el
 * correo, así que hay como mucho una fila por correo. Las reglas que la usan están en
 * {@link AuthService}.</p>
 */
@Entity
@Table(name = "pending_registrations")
public class PendingRegistration {

    @Id
    @Column(length = 120)
    private String email;

    @Column(length = 40)
    private String name;

    /** Hash BCrypt de la contraseña elegida. */
    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    /** Hash BCrypt del código: quien lea la tabla no puede usarlo. */
    @Column(name = "code_hash", length = 100)
    private String codeHash;

    /** Milisegundos en que el código deja de valer. */
    @Column(name = "code_expires_at")
    private long codeExpiresAt;

    @Column(name = "failed_attempts")
    private int failedAttempts;

    /** Milisegundos del último correo enviado; sirve para la espera entre envíos. */
    @Column(name = "last_sent_at")
    private long lastSentAt;

    @Column(name = "resend_count")
    private int resendCount;

    /** Constructor vacío que exige JPA para leer filas. */
    protected PendingRegistration() {
    }

    /**
     * Crea una fila nueva para un correo; el resto lo rellena {@link AuthService}.
     *
     * @param email correo normalizado.
     */
    public PendingRegistration(String email) {
        this.email = email;
    }

    /** @return correo (clave primaria). */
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

    /** @return hash de la contraseña. */
    public String getPasswordHash() {
        return passwordHash;
    }

    /** @param passwordHash hash de la contraseña. */
    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /** @return hash del código. */
    public String getCodeHash() {
        return codeHash;
    }

    /** @param codeHash hash del código. */
    public void setCodeHash(String codeHash) {
        this.codeHash = codeHash;
    }

    /** @return milisegundos de caducidad del código. */
    public long getCodeExpiresAt() {
        return codeExpiresAt;
    }

    /** @param codeExpiresAt milisegundos de caducidad del código. */
    public void setCodeExpiresAt(long codeExpiresAt) {
        this.codeExpiresAt = codeExpiresAt;
    }

    /** @return intentos fallidos. */
    public int getFailedAttempts() {
        return failedAttempts;
    }

    /** @param failedAttempts intentos fallidos. */
    public void setFailedAttempts(int failedAttempts) {
        this.failedAttempts = failedAttempts;
    }

    /** @return milisegundos del último correo enviado. */
    public long getLastSentAt() {
        return lastSentAt;
    }

    /** @param lastSentAt milisegundos del último correo enviado. */
    public void setLastSentAt(long lastSentAt) {
        this.lastSentAt = lastSentAt;
    }

    /** @return reenvíos hechos. */
    public int getResendCount() {
        return resendCount;
    }

    /** @param resendCount reenvíos hechos. */
    public void setResendCount(int resendCount) {
        this.resendCount = resendCount;
    }

}
