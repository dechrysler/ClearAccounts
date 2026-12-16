package es.upm.clearaccounts.backend.group;

/**
 * Pertenencia de un usuario a un grupo tal y como viaja en el JSON (objeto {@code GroupMember}
 * de docs/modelo-datos-y-api.md §3).
 *
 * @param groupId   id del grupo.
 * @param userId    id del miembro.
 * @param joinedAt  milisegundos de entrada al grupo.
 * @param updatedAt milisegundos de última modificación.
 */
public record GroupMemberDto(Long groupId, Long userId, long joinedAt, long updatedAt) {

    /**
     * Convierte la entidad {@link GroupMember} al DTO del contrato.
     *
     * @param member fila de {@code group_members}.
     * @return representación JSON.
     */
    public static GroupMemberDto from(GroupMember member) {
        return new GroupMemberDto(
                member.getId().getGroupId(),
                member.getId().getUserId(),
                member.getJoinedAt(),
                member.getUpdatedAt());
    }

}
