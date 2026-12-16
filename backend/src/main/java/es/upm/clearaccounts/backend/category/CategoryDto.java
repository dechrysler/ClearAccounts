package es.upm.clearaccounts.backend.category;

/**
 * Categoría tal y como viaja en el JSON (objeto {@code Category} de
 * docs/modelo-datos-y-api.md §3).
 *
 * @param id        id de la categoría.
 * @param name      nombre visible.
 * @param iconUrl   ruta relativa del icono.
 * @param colorHex  color hexadecimal {@code #RRGGBB}.
 * @param sortOrder orden en los desplegables.
 */
public record CategoryDto(Long id, String name, String iconUrl, String colorHex, int sortOrder) {

    /**
     * Convierte la entidad en DTO.
     *
     * @param category entidad leída de la base de datos.
     * @return representación JSON del contrato.
     */
    public static CategoryDto from(Category category) {
        return new CategoryDto(category.getId(), category.getName(), category.getIconUrl(),
                category.getColorHex(), category.getSortOrder());
    }

}
