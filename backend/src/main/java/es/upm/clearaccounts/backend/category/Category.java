package es.upm.clearaccounts.backend.category;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Categoría fija de gasto: tabla {@code categories} (docs/modelo-datos-y-api.md §2).
 *
 * <p>Las inserta {@link CategorySeeder} al arrancar el servidor. Se devuelve a la app a
 * través de {@link CategoryDto}.</p>
 */
@Entity
@Table(name = "categories")
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String name;

    /** Ruta relativa del icono (p. ej. {@code images/categories/restaurants.png}). */
    @Column(name = "icon_url", nullable = false, length = 300)
    private String iconUrl;

    /** Color hexadecimal en formato {@code #RRGGBB}. */
    @Column(name = "color_hex", nullable = false, length = 7)
    private String colorHex;

    /** Orden en el que aparece la categoría en los desplegables de la app. */
    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** Constructor vacío requerido por JPA. */
    protected Category() {
    }

    /**
     * Crea una categoría con sus datos fijos.
     *
     * @param name      nombre visible.
     * @param iconUrl   ruta relativa del icono.
     * @param colorHex  color hexadecimal {@code #RRGGBB}.
     * @param sortOrder posición de ordenación.
     */
    public Category(String name, String iconUrl, String colorHex, int sortOrder) {
        this.name = name;
        this.iconUrl = iconUrl;
        this.colorHex = colorHex;
        this.sortOrder = sortOrder;
    }

    /** @return id generado por la base de datos. */
    public Long getId() {
        return id;
    }

    /** @return nombre visible de la categoría. */
    public String getName() {
        return name;
    }

    /** @return ruta relativa del icono. */
    public String getIconUrl() {
        return iconUrl;
    }

    /** @return color en formato {@code #RRGGBB}. */
    public String getColorHex() {
        return colorHex;
    }

    /** @return orden de aparición en los desplegables. */
    public int getSortOrder() {
        return sortOrder;
    }

}
