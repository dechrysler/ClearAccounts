package es.upm.clearaccounts.backend.image;

import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Configura el servicio de archivos estáticos en {@code GET /images/**}: los iconos de
 * categoría desde el classpath y las imágenes subidas desde la carpeta configurada en
 * {@code app.upload-dir}.
 */
@Configuration
public class ImageWebConfig implements WebMvcConfigurer {

    private final Path uploadDir;

    public ImageWebConfig(@Value("${app.upload-dir:./uploads}") Path uploadDir) {
        this.uploadDir = uploadDir.toAbsolutePath().normalize();
    }

    /**
     * Registra primero {@code /images/categories/**} (más específico) y después
     * {@code /images/**} apuntando a la carpeta de subidas en disco.
     *
     * @param registry registro de manejadores de recursos de Spring MVC.
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/images/categories/**")
                .addResourceLocations("classpath:/static/images/categories/");

        String uploadLocation = uploadDir.toUri().toString();
        if (!uploadLocation.endsWith("/")) {
            uploadLocation += "/";
        }
        registry.addResourceHandler("/images/**")
                .addResourceLocations(uploadLocation);
    }

}
