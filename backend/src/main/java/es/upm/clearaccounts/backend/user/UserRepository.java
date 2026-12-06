package es.upm.clearaccounts.backend.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso a la tabla {@code users}. Spring Data genera la implementación y el SQL de cada
 * método a partir de su nombre. El correo tiene que llegar ya normalizado.
 */
public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Busca la cuenta de un correo (login).
     *
     * @param email correo normalizado.
     * @return el usuario, o vacío si no existe.
     */
    Optional<User> findByEmail(String email);

    /**
     * Dice si un correo ya tiene cuenta (registro), sin traer la fila entera.
     *
     * @param email correo normalizado.
     * @return true si ya existe.
     */
    boolean existsByEmail(String email);

}
