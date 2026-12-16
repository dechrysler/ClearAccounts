package es.upm.clearaccounts.data.image;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import es.upm.clearaccounts.BuildConfig;

/**
 * Comprueba que ApiUrls construye correctamente las URLs de las imágenes del backend.
 */
public class ApiUrlsTest {

    @Test
    public void resolvesRelativePath() {
        assertEquals(BuildConfig.API_BASE_URL + "images/9be2d0.jpg",
                ApiUrls.resolve("images/9be2d0.jpg"));
    }

    @Test
    public void stripsLeadingSlashFromRelativePath() {
        assertEquals(BuildConfig.API_BASE_URL + "images/categories/food.png",
                ApiUrls.resolve("/images/categories/food.png"));
    }
}
