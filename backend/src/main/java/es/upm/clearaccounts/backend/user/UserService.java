package es.upm.clearaccounts.backend.user;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.upm.clearaccounts.backend.common.ApiException;

/**
 * Reglas de negocio sencillas sobre usuarios: hoy solo "dame mis datos".
 *
 * <p>Existe para que el controlador ({@link UserController}) no hable directamente con la
 * base de datos: la capa de servicio es la que decide qué hacer si el usuario del token
 * ya no existe (responder 401 {@code UNAUTHORIZED}).</p>
 */
// @Service marca la clase como "componente de la capa de servicio": Spring la detecta al
// arrancar, crea una instancia y la inyecta donde haga falta.
@Service
public class UserService {

    private final UserRepository userRepository;

    /**
     * Spring inyecta el repositorio automáticamente (inyección por constructor).
     *
     * @param userRepository acceso a la tabla {@code users}.
     */
    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Devuelve los datos públicos de un usuario por su id.
     *
     * <p>Lo llama {@code GET /api/me} con el id que viaja en el claim {@code sub} del JWT.
     * Si el usuario ya no existe (por ejemplo, alguien borró la fila a mano), se responde
     * 401: el token ya no identifica a nadie.</p>
     *
     * @param userId id del usuario autenticado.
     * @return sus datos públicos, listos para el JSON.
     */
    // @Transactional(readOnly = true) abre una transacción solo de lectura: la conexión
    // con la base de datos se cierra al terminar el método y Hibernate no intenta guardar
    // cambios. Es una buena práctica en consultas.
    @Transactional(readOnly = true)
    public UserDto getById(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                        "La sesión no es válida. Vuelve a iniciar sesión"));
        return UserDto.from(user);
    }

}
