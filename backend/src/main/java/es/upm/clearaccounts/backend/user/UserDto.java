package es.upm.clearaccounts.backend.user;

/**
 * Datos públicos de un usuario tal y como viajan en el JSON (objeto {@code User} de
 * docs/modelo-datos-y-api.md §3). Existe para que el hash de la contraseña de
 * {@link User} nunca salga del servidor.
 *
 * @param id        id del usuario.
 * @param name      nombre visible.
 * @param email     correo en minúsculas.
 * @param avatarUrl ruta relativa del avatar o null.
 * @param updatedAt milisegundos de la última modificación.
 */
public record UserDto(Long id, String name, String email, String avatarUrl, long updatedAt) {

    /**
     * Convierte la entidad en DTO; es el único sitio donde se hace.
     *
     * @param user entidad leída de la base de datos.
     * @return sus datos públicos.
     */
    public static UserDto from(User user) {
        return new UserDto(user.getId(), user.getName(), user.getEmail(), user.getAvatarUrl(),
                user.getUpdatedAt());
    }

}
