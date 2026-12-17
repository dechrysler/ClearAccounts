package es.upm.clearaccounts.backend.group;

import java.security.SecureRandom;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.upm.clearaccounts.backend.common.ApiException;

/**
 * Reglas de negocio de los grupos y las invitaciones por código de 6 dígitos
 * (docs/modelo-datos-y-api.md §5 y docs/especificacion-funcional.md §6.7–6.8).
 */
@Service
public class GroupService {

    private static final int MAX_CODE_ATTEMPTS = 10;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ExpenseGroupRepository expenseGroupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final Supplier<String> codeGenerator;

    @Autowired
    public GroupService(ExpenseGroupRepository expenseGroupRepository,
            GroupMemberRepository groupMemberRepository) {
        this(expenseGroupRepository, groupMemberRepository,
                () -> String.format("%06d", SECURE_RANDOM.nextInt(1_000_000)));
    }

    /** Constructor para tests con generador de códigos determinista. */
    GroupService(ExpenseGroupRepository expenseGroupRepository,
            GroupMemberRepository groupMemberRepository,
            Supplier<String> codeGenerator) {
        this.expenseGroupRepository = expenseGroupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.codeGenerator = codeGenerator;
    }

    /**
     * Crea un grupo nuevo con código único de 6 dígitos y añade automáticamente al creador
     * como miembro en la misma transacción.
     *
     * @param currentUserId id del usuario del JWT.
     * @param request       nombre, tipo e imagen opcional.
     * @return grupo creado.
     */
    @Transactional
    public GroupDto create(Long currentUserId, GroupRequest request) {
        String name = normalizeName(request.name());
        String imageUrl = normalizeImageUrl(request.imageUrl());
        String inviteCode = generateUniqueInviteCode();

        ExpenseGroup saved = expenseGroupRepository.save(
                new ExpenseGroup(name, request.type(), imageUrl, inviteCode, currentUserId));
        groupMemberRepository.save(new GroupMember(saved.getId(), currentUserId));
        return GroupDto.from(saved);
    }

    /**
     * Edita un grupo existente. Pueden hacerlo su creador y su copropietario; el código de
     * invitación nunca cambia.
     *
     * @param currentUserId id del usuario del JWT.
     * @param groupId       id del grupo.
     * @param request       nuevos datos del grupo.
     * @return grupo actualizado.
     */
    @Transactional
    public GroupDto update(Long currentUserId, Long groupId, GroupRequest request) {
        ExpenseGroup group = expenseGroupRepository.findByIdAndDeletedFalse(groupId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Grupo no encontrado"));

        if (!group.getCreatedBy().equals(currentUserId) && !currentUserId.equals(group.getCoOwnerId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_CREATOR",
                    "Solo el creador o el copropietario pueden editar este grupo");
        }

        String name = normalizeName(request.name());
        String imageUrl = normalizeImageUrl(request.imageUrl());
        group.update(name, request.type(), imageUrl);
        ExpenseGroup saved = expenseGroupRepository.save(group);
        return GroupDto.from(saved);
    }

    /**
     * Nombra, cambia o quita (con {@code userId = null}) al copropietario del grupo. Solo lo
     * hace el creador, y el nuevo copropietario debe ser otro miembro del grupo. Como mucho
     * hay uno: nombrar a alguien sustituye al anterior.
     *
     * @param currentUserId id del usuario del JWT.
     * @param groupId       id del grupo.
     * @param request       id del nuevo copropietario o {@code null} para quitarlo.
     * @return grupo actualizado.
     */
    @Transactional
    public GroupDto setCoOwner(Long currentUserId, Long groupId, CoOwnerRequest request) {
        ExpenseGroup group = expenseGroupRepository.findByIdAndDeletedFalse(groupId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Grupo no encontrado"));

        if (!group.getCreatedBy().equals(currentUserId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_CREATOR",
                    "Solo el creador puede nombrar al copropietario");
        }

        Long userId = request.userId();
        if (userId != null) {
            if (userId.equals(group.getCreatedBy())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "userId: el creador no puede ser copropietario");
            }
            if (!groupMemberRepository.existsByIdGroupIdAndIdUserId(groupId, userId)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "userId: debe ser miembro del grupo");
            }
        }

        group.setCoOwner(userId);
        return GroupDto.from(expenseGroupRepository.save(group));
    }

    /**
     * Une al usuario autenticado al grupo con el código indicado. Si ya era miembro, no da
     * error y devuelve el grupo tal cual (especificación §6.8).
     *
     * @param currentUserId id del usuario del JWT.
     * @param request       código de invitación de 6 dígitos.
     * @return el grupo al que pertenece el usuario.
     */
    @Transactional
    public GroupDto join(Long currentUserId, JoinGroupRequest request) {
        String code = request.code().trim();
        ExpenseGroup group = expenseGroupRepository.findByInviteCodeAndDeletedFalse(code)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "INVALID_CODE",
                        "Código de invitación no válido"));

        if (!groupMemberRepository.existsByIdGroupIdAndIdUserId(group.getId(), currentUserId)) {
            groupMemberRepository.save(new GroupMember(group.getId(), currentUserId));
        }
        return GroupDto.from(group);
    }

    private String generateUniqueInviteCode() {
        for (int attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
            String candidate = codeGenerator.get();
            if (!expenseGroupRepository.existsByInviteCode(candidate)) {
                return candidate;
            }
        }
        throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "No se pudo generar un código de invitación único");
    }

    private static String normalizeName(String raw) {
        String trimmed = raw.trim();
        if (trimmed.length() < 2 || trimmed.length() > 40) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "name: debe tener entre 2 y 40 caracteres");
        }
        return trimmed;
    }

    private static String normalizeImageUrl(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (!trimmed.startsWith("images/")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "imageUrl: debe ser una ruta relativa que empiece por images/");
        }
        return trimmed;
    }

}
