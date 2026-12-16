package es.upm.clearaccounts.backend.category;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * {@code GET /api/categories}: devuelve la lista fija de categorías (docs/modelo-datos-y-api.md §5).
 */
@RestController
@RequestMapping("/api/categories")
@Tag(name = "Categorías")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    /**
     * Lista todas las categorías ordenadas por {@code sortOrder} (200).
     *
     * @return catálogo de categorías.
     */
    @Operation(summary = "Listar categorías")
    @GetMapping
    public List<CategoryDto> list() {
        return categoryService.findAll();
    }

}
