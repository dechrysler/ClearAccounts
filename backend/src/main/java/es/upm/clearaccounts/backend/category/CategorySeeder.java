package es.upm.clearaccounts.backend.category;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Inserta las 10 categorías fijas de {@code docs/modelo-datos-y-api.md §7} al arrancar el
 * servidor si la tabla está vacía.
 */
@Component
public class CategorySeeder implements ApplicationRunner {

    private final CategoryRepository categoryRepository;

    public CategorySeeder(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    /**
     * Si no hay categorías guardadas, crea las 10 del contrato en su orden oficial.
     *
     * @param args argumentos de arranque de Spring Boot.
     */
    @Override
    public void run(ApplicationArguments args) {
        if (categoryRepository.count() > 0) {
            return;
        }
        categoryRepository.saveAll(List.of(
                new Category("Alimentación", "images/categories/food.png", "#2A9D8F", 1),
                new Category("Restaurantes", "images/categories/restaurants.png", "#E07A5F", 2),
                new Category("Transporte", "images/categories/transport.png", "#3D5A80", 3),
                new Category("Ocio", "images/categories/leisure.png", "#9B5DE5", 4),
                new Category("Compras", "images/categories/shopping.png", "#F4A261", 5),
                new Category("Hogar", "images/categories/home.png", "#8D6E63", 6),
                new Category("Salud", "images/categories/health.png", "#E63946", 7),
                new Category("Suscripciones", "images/categories/subscriptions.png", "#457B9D", 8),
                new Category("Viajes", "images/categories/travel.png", "#00B4D8", 9),
                new Category("Otros", "images/categories/other.png", "#9E9E9E", 10)
        ));
    }

}
