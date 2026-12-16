package es.upm.clearaccounts.backend.expense;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.upm.clearaccounts.backend.category.CategoryRepository;
import es.upm.clearaccounts.backend.common.ApiException;

/**
 * Reglas de negocio de los gastos personales y compartidos (docs/modelo-datos-y-api.md §5
 * y docs/especificacion-funcional.md §6.3, §6.7 y §6.14).
 *
 * <p>Las partes del reparto las calcula la app; este servicio valida que cuadran al céntimo
 * (y al 100 % en {@code PERCENT}) sin recalcularlas.</p>
 */
@Service
public class ExpenseService {

    /** 100 % expresado en puntos básicos (100,00 % = 10000). */
    private static final int TOTAL_PERCENT_BP = 10_000;

    private final ExpenseRepository expenseRepository;
    private final ExpenseSplitRepository expenseSplitRepository;
    private final CategoryRepository categoryRepository;
    private final GroupMembershipChecker groupMembershipChecker;

    public ExpenseService(ExpenseRepository expenseRepository,
            ExpenseSplitRepository expenseSplitRepository,
            CategoryRepository categoryRepository,
            GroupMembershipChecker groupMembershipChecker) {
        this.expenseRepository = expenseRepository;
        this.expenseSplitRepository = expenseSplitRepository;
        this.categoryRepository = categoryRepository;
        this.groupMembershipChecker = groupMembershipChecker;
    }

    /**
     * Crea un gasto personal o compartido para el usuario autenticado.
     *
     * @param currentUserId id del usuario del JWT.
     * @param request       datos del gasto ya validados por {@code @Valid}.
     * @return el gasto creado en el formato del contrato.
     */
    @Transactional
    public ExpenseDto create(Long currentUserId, ExpenseRequest request) {
        NormalizedFields fields = validateAndNormalize(currentUserId, request);

        Expense expense = new Expense(
                request.groupId(),
                currentUserId,
                fields.payerId(),
                request.categoryId(),
                fields.concept(),
                fields.description(),
                request.amountCents(),
                request.date(),
                request.paymentMethod(),
                fields.receiptUrl(),
                fields.splitType());
        Expense saved = expenseRepository.save(expense);

        List<ExpenseSplit> savedSplits = saveSplitsIfShared(saved.getId(), fields.splitType(), fields.orderedSplits());
        return ExpenseDto.from(saved, savedSplits);
    }

    /**
     * Edita un gasto existente. Solo puede hacerlo su creador y no se permite cambiar
     * {@code groupId} (ni convertir personal en compartido o viceversa).
     *
     * @param currentUserId id del usuario del JWT.
     * @param expenseId     id del gasto a editar.
     * @param request       nuevos datos del gasto.
     * @return el gasto actualizado.
     */
    @Transactional
    public ExpenseDto update(Long currentUserId, Long expenseId, ExpenseRequest request) {
        Expense expense = findActiveExpenseOrThrow(expenseId);
        ensureCreator(expense, currentUserId, "Solo el creador puede editar este gasto");

        if (!Objects.equals(expense.getGroupId(), request.groupId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "groupId: no se puede cambiar el grupo ni el tipo de gasto al editar");
        }

        NormalizedFields fields = validateAndNormalize(currentUserId, request);
        expense.update(
                fields.payerId(),
                request.categoryId(),
                fields.concept(),
                fields.description(),
                request.amountCents(),
                request.date(),
                request.paymentMethod(),
                fields.receiptUrl(),
                fields.splitType());
        Expense saved = expenseRepository.save(expense);

        List<ExpenseSplit> savedSplits = null;
        if (saved.getGroupId() != null) {
            // Al editar un gasto compartido se sustituyen todas sus partes.
            expenseSplitRepository.deleteByIdExpenseId(saved.getId());
            expenseSplitRepository.flush();
            savedSplits = saveSplitsIfShared(saved.getId(), fields.splitType(), fields.orderedSplits());
        }
        return ExpenseDto.from(saved, savedSplits);
    }

    /**
     * Borra lógicamente un gasto ({@code deleted = true}) para propagarlo en la sincronización.
     * Solo puede hacerlo su creador.
     *
     * @param currentUserId id del usuario del JWT.
     * @param expenseId     id del gasto a borrar.
     */
    @Transactional
    public void delete(Long currentUserId, Long expenseId) {
        Expense expense = findActiveExpenseOrThrow(expenseId);
        ensureCreator(expense, currentUserId, "Solo el creador puede borrar este gasto");
        expense.markDeleted();
        expenseRepository.save(expense);
    }

    private Expense findActiveExpenseOrThrow(Long expenseId) {
        return expenseRepository.findByIdAndDeletedFalse(expenseId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Gasto no encontrado"));
    }

    private static void ensureCreator(Expense expense, Long currentUserId, String message) {
        if (!expense.getCreatedBy().equals(currentUserId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_CREATOR", message);
        }
    }

    private NormalizedFields validateAndNormalize(Long currentUserId, ExpenseRequest request) {
        if (!categoryRepository.existsById(request.categoryId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "categoryId: la categoría no existe");
        }

        String concept = request.concept().trim();
        String description = normalizeBlankToNull(request.description());
        String receiptUrl = normalizeReceiptUrl(request.receiptUrl());

        if (request.groupId() == null) {
            if (request.splitType() != null || (request.splits() != null && !request.splits().isEmpty())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "Un gasto personal no puede tener reparto");
            }
            // En un gasto personal el pagador es siempre el usuario del token.
            return new NormalizedFields(currentUserId, concept, description, receiptUrl, null, null);
        }

        Long groupId = request.groupId();
        if (!groupMembershipChecker.isMember(groupId, currentUserId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_MEMBER", "No eres miembro de este grupo");
        }
        if (request.payerId() == null || !groupMembershipChecker.isMember(groupId, request.payerId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SPLIT_MISMATCH",
                    "El pagador debe ser miembro del grupo");
        }
        if (request.splitType() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "splitType: es obligatorio en gastos compartidos");
        }
        if (request.splits() == null || request.splits().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SPLIT_MISMATCH",
                    "Un gasto compartido debe tener al menos un participante");
        }

        validateSplits(groupId, request.amountCents(), request.splitType(), request.splits());

        List<ExpenseSplitDto> orderedSplits = request.splits().stream()
                .sorted(Comparator.comparing(ExpenseSplitDto::userId))
                .toList();
        return new NormalizedFields(request.payerId(), concept, description, receiptUrl,
                request.splitType(), orderedSplits);
    }

    private void validateSplits(Long groupId, long totalAmountCents, SplitType splitType,
            List<ExpenseSplitDto> splits) {
        Set<Long> seenUsers = new HashSet<>();
        long sumAmount = 0;
        int sumPercentBp = 0;

        for (ExpenseSplitDto split : splits) {
            if (!seenUsers.add(split.userId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "SPLIT_MISMATCH",
                        "Hay participantes duplicados en el reparto");
            }
            if (!groupMembershipChecker.isMember(groupId, split.userId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "SPLIT_MISMATCH",
                        "Todos los participantes deben ser miembros del grupo");
            }
            sumAmount += split.amountCents();
            if (splitType == SplitType.PERCENT) {
                if (split.percentBp() == null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "SPLIT_MISMATCH",
                            "Todos los participantes deben indicar su porcentaje");
                }
                sumPercentBp += split.percentBp();
            }
        }

        if (sumAmount != totalAmountCents) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SPLIT_MISMATCH",
                    "Las partes no suman el importe del gasto");
        }
        if (splitType == SplitType.PERCENT && sumPercentBp != TOTAL_PERCENT_BP) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SPLIT_MISMATCH",
                    "Los porcentajes deben sumar el 100 %");
        }
    }

    private List<ExpenseSplit> saveSplitsIfShared(Long expenseId, SplitType splitType,
            List<ExpenseSplitDto> orderedSplits) {
        if (orderedSplits == null) {
            return null;
        }
        List<ExpenseSplit> entities = orderedSplits.stream()
                .map(s -> new ExpenseSplit(
                        expenseId,
                        s.userId(),
                        s.amountCents(),
                        splitType == SplitType.PERCENT ? s.percentBp() : null))
                .toList();
        return expenseSplitRepository.saveAll(entities);
    }

    private static String normalizeBlankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String normalizeReceiptUrl(String value) {
        String normalized = normalizeBlankToNull(value);
        if (normalized != null && !normalized.startsWith("images/")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "receiptUrl: debe ser una ruta relativa que empiece por images/");
        }
        return normalized;
    }

    private record NormalizedFields(
            Long payerId,
            String concept,
            String description,
            String receiptUrl,
            SplitType splitType,
            List<ExpenseSplitDto> orderedSplits) {
    }

}
