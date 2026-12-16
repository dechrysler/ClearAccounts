package es.upm.clearaccounts.backend.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import es.upm.clearaccounts.backend.common.ApiException;

/**
 * Tests unitarios de {@link UserService}: edición del perfil ({@code PUT /api/me}).
 */
class UserServiceTest {

    private UserRepository userRepository;
    private UserService service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        service = new UserService(userRepository);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    /** Actualiza nombre y avatar y refresca {@code updatedAt}. */
    @Test
    void updateMeUpdatesNameAvatarAndUpdatedAt() {
        User user = new User("Ana", "ana@example.com", "hash");
        ReflectionTestUtils.setField(user, "id", 7L);
        ReflectionTestUtils.setField(user, "updatedAt", 1L);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        UserDto dto = service.updateMe(7L, new UpdateMeRequest("  Ana María  ", "images/nuevo.jpg"));

        assertThat(dto.id()).isEqualTo(7L);
        assertThat(dto.name()).isEqualTo("Ana María");
        assertThat(dto.avatarUrl()).isEqualTo("images/nuevo.jpg");
        assertThat(dto.updatedAt()).isGreaterThan(1L);
    }

    /** Un nombre de 1 carácter da 400 {@code VALIDATION_ERROR}. */
    @Test
    void updateMeWithTooShortNameReturnsValidationError() {
        User user = new User("Ana", "ana@example.com", "hash");
        ReflectionTestUtils.setField(user, "id", 7L);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        assertApiError(() -> service.updateMe(7L, new UpdateMeRequest("A", null)),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    /** Un avatar con URL absoluta da 400 {@code VALIDATION_ERROR}. */
    @Test
    void updateMeWithNonRelativeAvatarReturnsValidationError() {
        User user = new User("Ana", "ana@example.com", "hash");
        ReflectionTestUtils.setField(user, "id", 7L);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        assertApiError(() -> service.updateMe(7L, new UpdateMeRequest("Ana", "https://ejemplo.com/a.jpg")),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    /** Un avatar en blanco se guarda como {@code null}. */
    @Test
    void updateMeWithBlankAvatarStoresNull() {
        User user = new User("Ana", "ana@example.com", "hash");
        ReflectionTestUtils.setField(user, "id", 7L);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        UserDto dto = service.updateMe(7L, new UpdateMeRequest("Ana", "   "));

        assertThat(dto.avatarUrl()).isNull();
    }

    /** Si el usuario del token ya no existe se responde 401 {@code UNAUTHORIZED}. */
    @Test
    void updateMeWithUnknownUserReturnsUnauthorized() {
        when(userRepository.findById(7L)).thenReturn(Optional.empty());

        assertApiError(() -> service.updateMe(7L, new UpdateMeRequest("Ana", null)),
                HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
    }

    private static void assertApiError(Runnable action, HttpStatus status, String code) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(status);
                    assertThat(apiEx.getCode()).isEqualTo(code);
                });
    }

}
