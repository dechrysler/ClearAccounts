package es.upm.clearaccounts.backend.auth;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio de la tabla {@code pending_registrations}.
 *
 * <p>La clave primaria es el correo, así que {@code findById(email)} y
 * {@code deleteById(email)} son las operaciones que usa el registro. No hacen falta
 * métodos derivados extra.</p>
 */
public interface PendingRegistrationRepository extends JpaRepository<PendingRegistration, String> {
}
