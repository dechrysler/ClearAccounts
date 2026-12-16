package es.upm.clearaccounts.backend.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;

/**
 * Tests unitarios de {@link CategorySeeder}: inserta las 10 categorías fijas solo si la
 * tabla está vacía.
 */
class CategorySeederTest {

    /** Si la tabla está vacía, inserta las 10 categorías del contrato ordenadas del 1 al 10. */
    @Test
    @SuppressWarnings("unchecked")
    void seedsTenCategoriesWhenTableIsEmpty() {
        CategoryRepository repository = mock(CategoryRepository.class);
        when(repository.count()).thenReturn(0L);
        CategorySeeder seeder = new CategorySeeder(repository);

        seeder.run(new DefaultApplicationArguments());

        ArgumentCaptor<List<Category>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        List<Category> saved = captor.getValue();
        assertThat(saved).hasSize(10);
        assertThat(saved.get(0).getName()).isEqualTo("Alimentación");
        assertThat(saved.get(0).getSortOrder()).isEqualTo(1);
        assertThat(saved.get(1).getIconUrl()).isEqualTo("images/categories/restaurants.png");
        assertThat(saved.get(9).getName()).isEqualTo("Otros");
        assertThat(saved.get(9).getSortOrder()).isEqualTo(10);
    }

    /** Si ya existen categorías, no vuelve a insertar nada. */
    @Test
    void doesNotSeedWhenCategoriesAlreadyExist() {
        CategoryRepository repository = mock(CategoryRepository.class);
        when(repository.count()).thenReturn(10L);
        CategorySeeder seeder = new CategorySeeder(repository);

        seeder.run(new DefaultApplicationArguments());

        verify(repository, never()).saveAll(org.mockito.ArgumentMatchers.any());
    }

}
