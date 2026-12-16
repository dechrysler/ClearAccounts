package es.upm.clearaccounts.backend.user;

import java.util.Collection;
import java.util.List;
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

    /**
     * Devuelve los usuarios con los ids indicados (usado por la sincronización).
     *
     * @param ids ids de los usuarios.
     * @return los usuarios encontrados.
     */
    List<User> findByIdIn(Collection<Long> ids);

}
