package es.upm.clearaccounts.backend.category;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso a la tabla {@code categories}.
 */
public interface CategoryRepository extends JpaRepository<Category, Long> {

    /**
     * Devuelve todas las categorías ordenadas por {@code sort_order} ascendente.
     *
     * @return lista ordenada para los desplegables.
     */
    List<Category> findAllByOrderBySortOrderAsc();

}
