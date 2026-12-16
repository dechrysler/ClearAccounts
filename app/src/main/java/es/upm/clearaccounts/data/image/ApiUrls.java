package es.upm.clearaccounts.data.image;

import es.upm.clearaccounts.BuildConfig;

/**
 * Convierte las rutas relativas de imágenes que devuelve el backend (por ejemplo,
 * "images/9be2d0.jpg") en URLs completas usando BuildConfig.API_BASE_URL.
 */
public final class ApiUrls {

    private ApiUrls() {
    }

    /**
     * Construye la URL completa de una imagen a partir de su ruta relativa en el servidor.
     *
     * @param path ruta relativa devuelta por el backend
     * @return URL lista para descargar la imagen
     */
    public static String resolve(String path) {
        String normalized = path.startsWith("/") ? path.substring(1) : path;
        return BuildConfig.API_BASE_URL + normalized;
    }
}
