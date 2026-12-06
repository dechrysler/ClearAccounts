package es.upm.clearaccounts.backend.user;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.upm.clearaccounts.backend.common.ApiException;
import es.upm.clearaccounts.backend.common.ErrorResponse;

/**
 * Reglas sobre usuarios. Hoy solo «dame mis datos» ({@code GET /api/me}).
 */
@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Devuelve los datos públicos del usuario del token.
     *
     * <p>Si el usuario ya no existe (alguien borró la fila), el token ya no identifica a
     * nadie: se responde el mismo 401 que sin token, para que la app vuelva al login.</p>
     *
     * @param userId id del claim {@code sub}.
     * @return sus datos públicos.
     */
    @Transactional(readOnly = true)
    public UserDto getById(long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        ErrorResponse.UNAUTHORIZED.error(), ErrorResponse.UNAUTHORIZED.message()));
        return UserDto.from(user);
    }

}
