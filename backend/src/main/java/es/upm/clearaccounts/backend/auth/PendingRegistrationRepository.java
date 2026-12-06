package es.upm.clearaccounts.backend.auth;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso a {@code pending_registrations}. La clave es el correo, así que basta con los
 * métodos heredados ({@code findById}, {@code save}, {@code delete}).
 */
public interface PendingRegistrationRepository extends JpaRepository<PendingRegistration, String> {
}
