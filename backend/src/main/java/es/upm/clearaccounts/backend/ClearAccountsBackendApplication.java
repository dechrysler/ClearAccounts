package es.upm.clearaccounts.backend;

import java.util.List;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * Punto de entrada del backend de ClearAccounts.
 *
 * <p>Es la primera clase que se ejecuta cuando arrancamos el servidor. Su misión es
 * arrancar Spring Boot, que a su vez crea y conecta todas las piezas de la aplicación
 * (controladores, servicios, repositorios, conexión a PostgreSQL...).</p>
 *
 * <p>Existe porque un proyecto Spring Boot siempre necesita una clase "main" con la anotación
 * {@code @SpringBootApplication}. Más adelante, los controladores y servicios se irán
 * añadiendo en sus propios paquetes ({@code auth}, {@code expense}, {@code group}...).</p>
 *
 * <p>Antes de arrancar comprueba también que están definidos los secretos obligatorios
 * ({@code DB_PASSWORD} y {@code JWT_SECRET}); ver {@link RequiredSecretsCheck}.</p>
 */
// @SpringBootApplication activa tres cosas a la vez: la configuración automática de Spring Boot
// (crea el servidor web, el pool de conexiones, etc. según las dependencias del pom),
// el escaneo de componentes (busca clases con @Controller, @Service, @Repository en este
// paquete y subpaquetes) y la configuración adicional de la propia clase.
@SpringBootApplication
public class ClearAccountsBackendApplication {

    /**
     * Método "main" de Java: lo llama la JVM al ejecutar el programa.
     *
     * <p>{@link SpringApplication#run(String...)} crea el "contexto" de Spring (el
     * contenedor donde viven todos los objetos de la aplicación), lo arranca y deja el
     * servidor escuchando peticiones HTTP hasta que lo paramos con Ctrl+C. Antes se le
     * añade el {@link RequiredSecretsCheck}.</p>
     *
     * @param args argumentos de línea de comandos (normalmente vacíos).
     */
    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(ClearAccountsBackendApplication.class);
        app.addListeners(new RequiredSecretsCheck());
        app.run(args);
    }

    /**
     * Para el arranque con un mensaje claro si falta {@code DB_PASSWORD} o
     * {@code JWT_SECRET}.
     *
     * <p><b>Por qué hace falta.</b> En {@code application.yml} los secretos no tienen valor
     * por defecto (el repositorio es público). Si falta uno, Spring no siempre se queja: con
     * la contraseña de la base de datos, por ejemplo, intentaría conectarse con el texto
     * literal {@code "${DB_PASSWORD}"} y el error sería un confuso "password authentication
     * failed". Con esta comprobación el arranque se para al principio diciendo qué falta y
     * cómo arreglarlo.</p>
     *
     * <p><b>Cuándo se ejecuta.</b> Es un "listener" (oyente) del evento
     * {@link ApplicationEnvironmentPreparedEvent}, que Spring lanza cuando ya ha leído
     * {@code application.yml}, el archivo {@code .env} y las variables de entorno, pero
     * todavía no ha creado ningún objeto (ni la conexión a PostgreSQL ni los servicios).
     * Los tests con {@code @WebMvcTest} no pasan por {@code main}, así que no les
     * afecta.</p>
     */
    static class RequiredSecretsCheck implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

        /** Variables que deben existir y no estar vacías para arrancar. */
        private static final List<String> REQUIRED = List.of("DB_PASSWORD", "JWT_SECRET");

        /**
         * Comprueba las variables y, si falta alguna, lanza una excepción que para el
         * arranque.
         *
         * @param event evento con el {@link Environment} ya preparado.
         * @throws IllegalStateException con la lista de variables que faltan.
         */
        @Override
        public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
            Environment env = event.getEnvironment();
            // hasText = no es null, ni vacío, ni solo espacios ("JWT_SECRET=" también falla).
            List<String> missing = REQUIRED.stream()
                    .filter(name -> !StringUtils.hasText(env.getProperty(name)))
                    .toList();
            if (!missing.isEmpty()) {
                throw new IllegalStateException("Faltan variables obligatorias: " + missing
                        + ". En local: copia backend/.env.example a backend/.env, rellénalas y arranca"
                        + " desde la carpeta backend/. En el servidor: defínelas como variables de entorno.");
            }
        }

    }

}
