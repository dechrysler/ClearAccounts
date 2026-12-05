package es.upm.clearaccounts.backend.user;

/**
 * Datos públicos de un usuario, tal y como viajan en el JSON.
 *
 * <p>La entidad {@link User} contiene el hash de la contraseña, y eso no puede salir del
 * servidor. Por eso la API responde siempre este record, con exactamente los campos del
 * contrato (docs/modelo-datos-y-api.md §3): {@code id, name, email, avatarUrl, updatedAt}.</p>
 *
 * <p>Aparece en el registro verificado, en el login y en {@code GET /api/me}.</p>
 *
 * @param id        id interno del usuario.
 * @param name      nombre visible.
 * @param email     correo en minúsculas.
 * @param avatarUrl ruta relativa del avatar o {@code null}.
 * @param updatedAt milisegundos de la última modificación.
 */
public record UserDto(Long id, String name, String email, String avatarUrl, long updatedAt) {

    /**
     * Construye el DTO a partir de la entidad.
     *
     * <p>Es el único punto donde se "traduce" User → JSON, así nunca se filtra el hash
     * de la contraseña.</p>
     *
     * @param user entidad leída de la base de datos.
     * @return los datos públicos del usuario.
     */
    public static UserDto from(User user) {
        return new UserDto(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getAvatarUrl(),
                user.getUpdatedAt());
    }

}
