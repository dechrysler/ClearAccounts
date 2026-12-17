package es.upm.clearaccounts.backend.group;

/**
 * Grupo tal y como viaja en el JSON (objeto {@code Group} de docs/modelo-datos-y-api.md §3).
 */
public record GroupDto(
        Long id,
        String name,
        GroupType type,
        String imageUrl,
        String inviteCode,
        Long createdBy,
        Long coOwnerId,
        long createdAt,
        long updatedAt,
        boolean deleted) {

    /**
     * Convierte la entidad {@link ExpenseGroup} al DTO del contrato.
     *
     * @param group entidad guardada en la base de datos.
     * @return representación JSON.
     */
    public static GroupDto from(ExpenseGroup group) {
        return new GroupDto(
                group.getId(),
                group.getName(),
                group.getType(),
                group.getImageUrl(),
                group.getInviteCode(),
                group.getCreatedBy(),
                group.getCoOwnerId(),
                group.getCreatedAt(),
                group.getUpdatedAt(),
                group.isDeleted());
    }

}
