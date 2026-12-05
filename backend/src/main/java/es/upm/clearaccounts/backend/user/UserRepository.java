package es.upm.clearaccounts.backend.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio de acceso a la tabla {@code users}.
 *
 * <p>Es una interfaz: Spring Data JPA genera sola la implementación al arrancar. Basta con
 * declarar los métodos y Spring deduce el SQL por el nombre (no hay que escribirlo).</p>
 *
 * <p>Lo usan {@code AuthService} (registro y login) y {@code UserService}
 * ({@code GET /api/me}).</p>
 */
// JpaRepository<Entidad, TipoDeId> ya trae save, findById, findAll, delete… Además,
// deduce consultas a partir del nombre del método ("query derivation").
public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * Busca un usuario por su correo exacto.
     *
     * <p>Spring genera {@code SELECT * FROM users WHERE email = ?}. El correo tiene que
     * venir ya normalizado (minúsculas y sin espacios), porque PostgreSQL compara de forma
     * sensible a mayúsculas.</p>
     *
     * @param email correo normalizado.
     * @return el usuario si existe; {@link Optional} vacío si no.
     */
    // "findBy" + "Email" ⇒ WHERE email = :email. Devuelve Optional porque puede no existir.
    Optional<User> findByEmail(String email);

    /**
     * Comprueba si un correo ya está registrado.
     *
     * <p>Se usa en el registro para responder 409 {@code EMAIL_TAKEN} sin traer la fila
     * entera.</p>
     *
     * @param email correo normalizado.
     * @return {@code true} si ya hay un usuario con ese correo.
     */
    // "existsBy" + "Email" ⇒ SELECT COUNT(*) > 0 … WHERE email = :email.
    boolean existsByEmail(String email);

}
