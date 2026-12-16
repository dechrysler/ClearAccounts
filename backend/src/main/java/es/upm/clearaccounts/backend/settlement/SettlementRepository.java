package es.upm.clearaccounts.backend.settlement;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso a la tabla {@code settlements}.
 */
public interface SettlementRepository extends JpaRepository<Settlement, Long> {

    /**
     * Busca una liquidación activa (no borrada lógicamente) por su id.
     *
     * @param id id de la liquidación.
     * @return la liquidación si existe y {@code deleted == false}.
     */
    Optional<Settlement> findByIdAndDeletedFalse(Long id);

    /**
     * Devuelve todas las liquidaciones de los grupos indicados, incluidas las borradas
     * lógicamente (sincronización).
     *
     * @param groupIds ids de los grupos.
     * @return liquidaciones de esos grupos.
     */
    List<Settlement> findByGroupIdIn(Collection<Long> groupIds);

}
