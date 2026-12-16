package es.upm.clearaccounts.backend.user;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.upm.clearaccounts.backend.common.ApiException;
import es.upm.clearaccounts.backend.common.ErrorResponse;

/**
 * Reglas sobre usuarios: {@code GET /api/me} y {@code PUT /api/me}.
 */
@Service
public class UserService {

    private static final int MAX_AVATAR_URL_LENGTH = 300;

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
        return UserDto.from(findUserOrUnauthorized(userId));
    }

    /**
     * Actualiza el nombre y el avatar del usuario del token y refresca su {@code updatedAt}.
     *
     * <p>El nombre debe tener entre 2 y 40 caracteres (400 {@code VALIDATION_ERROR}) y el
     * avatar es opcional, pero si viene debe ser una ruta relativa que empiece por
     * {@code images/} (400 {@code VALIDATION_ERROR}). Si el usuario del token ya no existe
     * se responde 401, igual que en {@link #getById}.</p>
     *
     * @param userId  id del claim {@code sub}.
     * @param request nuevos datos del perfil.
     * @return los datos públicos actualizados.
     */
    @Transactional
    public UserDto updateMe(long userId, UpdateMeRequest request) {
        User user = findUserOrUnauthorized(userId);
        String name = normalizeName(request.name());
        String avatarUrl = normalizeAvatarUrl(request.avatarUrl());
        user.updateProfile(name, avatarUrl);
        return UserDto.from(userRepository.save(user));
    }

    private User findUserOrUnauthorized(long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        ErrorResponse.UNAUTHORIZED.error(), ErrorResponse.UNAUTHORIZED.message()));
    }

    private static String normalizeName(String raw) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.length() < 2 || trimmed.length() > 40) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "name: debe tener entre 2 y 40 caracteres");
        }
        return trimmed;
    }

    private static String normalizeAvatarUrl(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (!trimmed.startsWith("images/")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "avatarUrl: debe ser una ruta relativa que empiece por images/");
        }
        if (trimmed.length() > MAX_AVATAR_URL_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "avatarUrl: máximo 300 caracteres");
        }
        return trimmed;
    }

}
