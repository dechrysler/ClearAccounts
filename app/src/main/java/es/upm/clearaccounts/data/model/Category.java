package es.upm.clearaccounts.data.model;

import com.google.gson.annotations.SerializedName;

/**
 * Categoría fija de gasto servida por el backend junto con su icono y color.
 */
public final class Category {

    @SerializedName("id")
    private final long id;

    @SerializedName("name")
    private final String name;

    @SerializedName("iconUrl")
    private final String iconUrl;

    @SerializedName("colorHex")
    private final String colorHex;

    @SerializedName("sortOrder")
    private final int sortOrder;

    /**
     * Crea una instancia de categoría.
     *
     * @param id identificador de la categoría en el servidor
     * @param name nombre visible
     * @param iconUrl ruta relativa del icono
     * @param colorHex color en formato hexadecimal (#RRGGBB)
     * @param sortOrder posición para ordenar las categorías en los desplegables
     */
    public Category(long id, String name, String iconUrl, String colorHex, int sortOrder) {
        this.id = id;
        this.name = name;
        this.iconUrl = iconUrl;
        this.colorHex = colorHex;
        this.sortOrder = sortOrder;
    }

    /** Devuelve el identificador de la categoría. */
    public long getId() {
        return id;
    }

    /** Devuelve el nombre visible de la categoría. */
    public String getName() {
        return name;
    }

    /** Devuelve la ruta relativa del icono en el servidor. */
    public String getIconUrl() {
        return iconUrl;
    }

    /** Devuelve el color hexadecimal (#RRGGBB) asociado a la categoría. */
    public String getColorHex() {
        return colorHex;
    }

    /** Devuelve el orden de aparición en listas y desplegables. */
    public int getSortOrder() {
        return sortOrder;
    }
}
